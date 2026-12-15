package net.coderbot.iris.shaderpack;

import com.google.common.collect.ImmutableList;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.stream.JsonReader;
import it.unimi.dsi.fastutil.objects.Object2ObjectArrayMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.coderbot.iris.Iris;
import net.coderbot.iris.colorspace.ColorSpace;
import net.coderbot.iris.features.FeatureFlags;
import net.coderbot.iris.gl.image.ImageInformation;
import net.coderbot.iris.shaderpack.include.AbsolutePackPath;
import net.coderbot.iris.shaderpack.include.IncludeGraph;
import net.coderbot.iris.shaderpack.include.IncludeProcessor;
import net.coderbot.iris.shaderpack.include.ShaderPackSourceNames;
import net.coderbot.iris.shaderpack.materialmap.NamespacedId;
import net.coderbot.iris.shaderpack.option.ProfileSet;
import net.coderbot.iris.shaderpack.option.ShaderPackOptions;
import net.coderbot.iris.shaderpack.option.menu.OptionMenuContainer;
import net.coderbot.iris.shaderpack.option.values.MutableOptionValues;
import net.coderbot.iris.shaderpack.option.values.OptionValues;
import net.coderbot.iris.shaderpack.preprocessor.JcppProcessor;
import net.coderbot.iris.shaderpack.preprocessor.PropertiesPreprocessor;
import net.coderbot.iris.shaderpack.texture.CustomTextureData;
import net.coderbot.iris.shaderpack.texture.TextureFilteringData;
import net.coderbot.iris.shaderpack.texture.TextureStage;
import net.coderbot.iris.uniforms.custom.CustomUniforms;
import org.jetbrains.annotations.Nullable;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

public class ShaderPack {
    private static final Gson GSON = new Gson();

    private final ProgramSet base;
    private final Map<NamespacedId, ProgramSetInterface> overrides;

    private final IdMap idMap;
    private final LanguageMap languageMap;
    private final EnumMap<TextureStage, Object2ObjectMap<String, CustomTextureData>> customTextureDataMap = new EnumMap<>(TextureStage.class);
    private final CustomTextureData customNoiseTexture;
    private final ShaderPackOptions shaderPackOptions;
    private final OptionMenuContainer menuContainer;

    private final ProfileSet.ProfileResult profile;
    private final String profileInfo;

    private final Function<AbsolutePackPath, String> sourceProvider;
    private final ShaderProperties shaderProperties;
    /**
     * Parsed {@code uniform.<type>.<name>} / {@code variable.<type>.<name>} declarations, kept as a
     * builder until the rendering pipeline supplies the fixed input uniforms.
     */
    public final CustomUniforms.Builder customUniforms;
    private final List<ImageInformation> irisCustomImages;
    private final List<String> dimensionIds;
    private Map<NamespacedId, String> dimensionMap;

    public ShaderPack(Path root, Iterable<StringPair> environmentDefines) throws IOException, IllegalStateException {
        this(root, Collections.emptyMap(), environmentDefines);
    }

    /**
     * Reads a shader pack from the disk.
     *
     * @param root The path to the "shaders" directory within the shader pack. The created ShaderPack will not retain
     *             this path in any form; once the constructor exits, all disk I/O needed to load this shader pack will
     *             have completed, and there is no need to hold on to the path for that reason.
     * @throws IOException if there are any IO errors during shader pack loading.
     */
    public ShaderPack(Path root, Map<String, String> changedConfigs, Iterable<StringPair> environmentDefines) throws IOException, IllegalStateException {
        // A null path is not allowed.
        Objects.requireNonNull(root);

        // Port of modern Oculus' ShaderPack wiring: the Iris replacements (BIOME_* / CAT_*) are
        // part of the environment defines for everything that follows — shaders.properties
        // preprocessing, GLSL preprocessing and the id map — not only for program compilation.
        // Without this, packs that compare `biome`/`biome_category` against those identifiers in
        // their custom-uniform expressions fail to resolve (Mellow v3.5, 2026-11-12).
        List<StringPair> irisEnvironmentDefines = new ArrayList<>(ImmutableList.copyOf(environmentDefines));
        irisEnvironmentDefines.addAll(IrisDefines.createIrisReplacements());
        environmentDefines = ImmutableList.copyOf(irisEnvironmentDefines);


        ImmutableList.Builder<AbsolutePackPath> starts = ImmutableList.builder();
        ImmutableList<String> potentialFileNames = ShaderPackSourceNames.POTENTIAL_STARTS;

        ShaderPackSourceNames.findPresentSources(starts, root, AbsolutePackPath.fromAbsolutePath("/"),
                potentialFileNames);

        dimensionIds = new ArrayList<>();

        final boolean[] hasDimensionIds = {false}; // Thanks Java

        // This cannot be done in IDMap, as we do not have the include graph, and subsequently the shader settings.
        List<String> dimensionIdCreator = loadProperties(root, "dimension.properties", environmentDefines).map(dimensionProperties -> {
            hasDimensionIds[0] = dimensionProperties.size() > 0;
            dimensionMap = parseDimensionMap(dimensionProperties, "dimension.", "dimension.properties");
            return parseDimensionIds(dimensionProperties, "dimension.");
        }).orElse(new ArrayList<>());

        if (!hasDimensionIds[0]) {
            dimensionMap = new Object2ObjectArrayMap<>();

            if (Files.exists(root.resolve("world0"))) {
                dimensionIdCreator.add("world0");
                dimensionMap.putIfAbsent(DimensionId.OVERWORLD, "world0");
                dimensionMap.putIfAbsent(new NamespacedId("*", "*"), "world0");
            }
            if (Files.exists(root.resolve("world-1"))) {
                dimensionIdCreator.add("world-1");
                dimensionMap.putIfAbsent(DimensionId.NETHER, "world-1");
            }
            if (Files.exists(root.resolve("world1"))) {
                dimensionIdCreator.add("world1");
                dimensionMap.putIfAbsent(DimensionId.END, "world1");
            }
        }

        for (String id : dimensionIdCreator) {
            if (ShaderPackSourceNames.findPresentSources(starts, root, AbsolutePackPath.fromAbsolutePath("/" + id),
                    potentialFileNames)) {
                dimensionIds.add(id);
            }
        }

        // Read all files and included files recursively
        IncludeGraph graph = new IncludeGraph(root, starts.build());

        if (!graph.getFailures().isEmpty()) {
            graph.getFailures().forEach((path, error) -> {
                Iris.logger.error("{}", error.toString());
            });

            throw new IOException("Failed to resolve some #include directives, see previous messages for details");
        }

        this.languageMap = new LanguageMap(root.resolve("lang"));

        // Discover, merge, and apply shader pack options
        this.shaderPackOptions = new ShaderPackOptions(graph, changedConfigs);
        graph = this.shaderPackOptions.getIncludes();

        Iterable<StringPair> finalEnvironmentDefines = environmentDefines;
        this.shaderProperties = loadProperties(root, "shaders.properties")
                .map(source -> new ShaderProperties(source, shaderPackOptions, finalEnvironmentDefines))
                .orElseGet(ShaderProperties::empty);
        this.customUniforms = shaderProperties.getCustomUniforms();
        this.irisCustomImages = shaderProperties.getIrisCustomImages();

        if (!FeatureFlags.isInvalid("CUSTOM_IMAGES") && !irisCustomImages.isEmpty()) {
            boolean customImagesRequested = false;

            for (String flag : shaderProperties.getRequiredFeatureFlags()) {
                if ("CUSTOM_IMAGES".equalsIgnoreCase(flag)) {
                    customImagesRequested = true;
                    break;
                }
            }

            if (!customImagesRequested) {
                for (String flag : shaderProperties.getOptionalFeatureFlags()) {
                    if ("CUSTOM_IMAGES".equalsIgnoreCase(flag)) {
                        customImagesRequested = true;
                        break;
                    }
                }
            }

            if (!customImagesRequested) {
                throw new IllegalStateException("Custom images are being used, but the feature flag for custom images hasn't been set! Please set either a requirement or check for custom images' feature flag using \"iris.features.required/optional = CUSTOM_IMAGES\".");
            }
        }

        List<String> invalidFeatureFlags = shaderProperties.getRequiredFeatureFlags().stream()
                .filter(FeatureFlags::isInvalid).collect(Collectors.toList());

        if (!invalidFeatureFlags.isEmpty()) {
            // Calling setShadersEnabledAndApply here recursively reloads Iris and closes
            // this pack's ZIP, then returns to this constructor's IdMap/texture reads.
            // Abort construction; the loader owns UI, configuration and ZIP cleanup.
            throw new UnsupportedFeaturesException(invalidFeatureFlags);
        }
        List<StringPair> newEnvDefines = new ArrayList<>();
        environmentDefines.forEach(newEnvDefines::add);

        if (shaderProperties.supportsColorCorrection().orElse(false)) {
            for (ColorSpace space : ColorSpace.values()) {
                newEnvDefines.add(new StringPair("COLOR_SPACE_" + space.name(), String.valueOf(space.ordinal())));
            }
        }

        List<String> optionalFeatureFlags = shaderProperties.getOptionalFeatureFlags().stream().filter(flag -> !FeatureFlags.isInvalid(flag)).collect(Collectors.toList());

        if (!optionalFeatureFlags.isEmpty()) {
            optionalFeatureFlags.forEach(flag -> newEnvDefines.add(new StringPair("IRIS_FEATURE_" + flag, "")));
        }

        environmentDefines = ImmutableList.copyOf(newEnvDefines);

        ProfileSet profiles = ProfileSet.fromTree(shaderProperties.getProfiles(), this.shaderPackOptions.getOptionSet());
        this.profile = profiles.scan(this.shaderPackOptions.getOptionSet(), this.shaderPackOptions.getOptionValues());

        // Get programs that should be disabled from the detected profile
        List<String> disabledPrograms = new ArrayList<>();
        this.profile.current.ifPresent(profile -> disabledPrograms.addAll(profile.disabledPrograms));
        // Add programs that are disabled by shader options
        shaderProperties.getConditionallyEnabledPrograms().forEach((program, shaderOption) -> {
            if ("true".equals(shaderOption)) return;

            // BSL uses composite expressions here, e.g.
            // program.world0/composite7.enabled=TAA && !RETRO_FILTER.
            // Treating the whole string as one option name made the lookup fall back to
            // true, so composite7 (TAA) and composite6 (FXAA) were always enabled even
            // when the user disabled TAA / enabled Retro Filter.
            if ("false".equals(shaderOption)
                    || !iris$evaluateCondition(this.shaderPackOptions.getOptionValues(), shaderOption)) {
                disabledPrograms.add(program);
            }
        });

        this.menuContainer = new OptionMenuContainer(shaderProperties, this.shaderPackOptions, profiles);

        {
            String profileName = getCurrentProfileName();
            OptionValues profileGameSettings = new MutableOptionValues(
                    this.shaderPackOptions.getOptionSet(), this.profile.current.map(p -> p.optionValues).orElse(new HashMap<>()));

            int userOptionsChanged = this.shaderPackOptions.getOptionValues().getOptionsChanged() - profileGameSettings.getOptionsChanged();

            this.profileInfo = "Profile: " + profileName + " (+" + userOptionsChanged + " option" + (userOptionsChanged == 1 ? "" : "s") + " changed by user)";
        }

        Iris.logger.info(this.profileInfo);

        // Prepare our include processor
        IncludeProcessor includeProcessor = new IncludeProcessor(graph);

        // Set up our source provider for creating ProgramSets
        Iterable<StringPair> finalEnvironmentDefines1 = environmentDefines;
        this.sourceProvider = (path) -> {
            String pathString = path.getPathString();
            // Removes the first "/" in the path if present, and the file
            // extension in order to represent the path as its program name
            String programString = pathString.substring(pathString.indexOf("/") == 0 ? 1 : 0, pathString.lastIndexOf("."));

            // Return an empty program source if the program is disabled by the current profile
            if (disabledPrograms.contains(programString)) {
                return null;
            }

            ImmutableList<String> lines = includeProcessor.getIncludedFile(path);

            if (lines == null) {
                Iris.logger.info("Source provider [" + pathString + "]: lines=null, returning null");
                return null;
            }

            StringBuilder builder = new StringBuilder();

            for (String line : lines) {
                builder.append(line);
                builder.append('\n');
            }

            // Apply GLSL preprocessor to source, while making environment defines available.
            //
            // This uses similar techniques to the *.properties preprocessor to avoid actually putting
            // #define statements in the actual source - instead, we tell the preprocessor about them
            // directly. This removes one obstacle to accurate reporting of line numbers for errors,
            // though there exist many more (such as relocating all #extension directives and similar things)
            String source = builder.toString();
            Iris.logger.info("Source provider [" + pathString + "]: " + lines.size() + " lines, pre-JCPP length=" + source.length());
            Iris.logger.info("Source provider [" + pathString + "]: first 300 chars: " + source.substring(0, Math.min(300, source.length())));
            source = JcppProcessor.glslPreprocessSource(source, finalEnvironmentDefines1);
            Iris.logger.info("Source provider [" + pathString + "]: post-JCPP length=" + source.length());
            if (source.length() < 200) {
                Iris.logger.info("Source provider [" + pathString + "]: post-JCPP full source: [" + source + "]");
            } else {
                Iris.logger.info("Source provider [" + pathString + "]: post-JCPP first 300 chars: " + source.substring(0, Math.min(300, source.length())));
            }

            return source;
        };

        this.base = new ProgramSet(AbsolutePackPath.fromAbsolutePath("/" + dimensionMap.getOrDefault(new NamespacedId("*", "*"), "")), sourceProvider, shaderProperties, this);

        this.overrides = new HashMap<>();

        this.idMap = new IdMap(root, shaderPackOptions, environmentDefines);

        customNoiseTexture = shaderProperties.getNoiseTexturePath().map(path -> {
            try {
                return readTexture(root, path);
            } catch (IOException e) {
                Iris.logger.error("Unable to read the custom noise texture at " + path, e);

                return null;
            }
        }).orElse(null);

        shaderProperties.getCustomTextures().forEach((textureStage, customTexturePropertiesMap) -> {
            Object2ObjectMap<String, CustomTextureData> innerCustomTextureDataMap = new Object2ObjectOpenHashMap<>();
            customTexturePropertiesMap.forEach((samplerName, path) -> {
                try {
                    innerCustomTextureDataMap.put(samplerName, readTexture(root, path));
                } catch (IOException e) {
                    Iris.logger.error("Unable to read the custom texture at " + path, e);
                }
            });

            customTextureDataMap.put(textureStage, innerCustomTextureDataMap);
        });
    }

    // TODO: Copy-paste from IdMap, find a way to deduplicate this

    /**
     * Loads properties from a properties file in a shaderpack path
     */
    private static Optional<Properties> loadProperties(Path shaderPath, String name,
                                                       Iterable<StringPair> environmentDefines) {
        String fileContents = readProperties(shaderPath, name);
        if (fileContents == null) {
            return Optional.empty();
        }

        String processed = PropertiesPreprocessor.preprocessSource(fileContents, environmentDefines);

        StringReader propertiesReader = new StringReader(processed);

        // Note: ordering of properties is significant
        // See https://github.com/IrisShaders/Iris/issues/1327 and the relevant putIfAbsent calls in
        // BlockMaterialMapping
        Properties properties = new OrderBackedProperties();
        try {
            properties.load(propertiesReader);
        } catch (IOException e) {
            Iris.logger.error("Error loading " + name + " at " + shaderPath, e);

            return Optional.empty();
        }

        return Optional.of(properties);
    }

    private static Map<NamespacedId, String> parseDimensionMap(Properties properties, String keyPrefix, String fileName) {
        Map<NamespacedId, String> overrides = new Object2ObjectArrayMap<>();

        properties.forEach((keyObject, valueObject) -> {
            String key = (String) keyObject;
            String value = (String) valueObject;

            if (!key.startsWith(keyPrefix)) {
                // Not a valid line, ignore it
                return;
            }

            key = key.substring(keyPrefix.length());

            for (String part : value.split("\\s+")) {
                if (part.equals("*")) {
                    overrides.put(new NamespacedId("*", "*"), key);
                }
                overrides.put(new NamespacedId(part), key);
            }
        });

        return overrides;
    }

    @Nullable
    private static ProgramSet loadOverrides(boolean has, AbsolutePackPath path, Function<AbsolutePackPath, String> sourceProvider,
                                            ShaderProperties shaderProperties, ShaderPack pack) {
        if (has) {
            return new ProgramSet(path, sourceProvider, shaderProperties, pack);
        }

        return null;
    }

    // TODO: Copy-paste from IdMap, find a way to deduplicate this
    private static Optional<String> loadProperties(Path shaderPath, String name) {
        String fileContents = readProperties(shaderPath, name);
        if (fileContents == null) {
            return Optional.empty();
        }

        return Optional.of(fileContents);
    }

    private static String readProperties(Path shaderPath, String name) {
        try {
            // Property files should be encoded in ISO_8859_1.
            return new String(Files.readAllBytes(shaderPath.resolve(name)), StandardCharsets.ISO_8859_1);
        } catch (NoSuchFileException e) {
            Iris.logger.debug("An " + name + " file was not found in the current shaderpack");

            return null;
        } catch (IOException e) {
            Iris.logger.error("An IOException occurred reading " + name + " from the current shaderpack", e);

            return null;
        }
    }

    private List<String> parseDimensionIds(Properties dimensionProperties, String keyPrefix) {
        List<String> names = new ArrayList<>();

        dimensionProperties.forEach((keyObject, value) -> {
            String key = (String) keyObject;
            if (!key.startsWith(keyPrefix)) {
                // Not a valid line, ignore it
                return;
            }

            key = key.substring(keyPrefix.length());

            names.add(key);
        });

        return names;
    }

    private String getCurrentProfileName() {
        return profile.current.map(p -> p.name).orElse("Custom");
    }

    public String getProfileInfo() {
        return profileInfo;
    }

    // TODO: Implement raw texture data types
    public CustomTextureData readTexture(Path root, String path) throws IOException {
        CustomTextureData customTextureData;
        if (path.contains(":")) {
            String[] parts = path.split(":");

            if (parts.length > 2) {
                Iris.logger.warn("Resource location " + path + " contained more than two parts?");
            }

            if (parts[0].equals("minecraft") && (parts[1].equals("dynamic/lightmap_1") || parts[1].equals("dynamic/light_map_1"))) {
                customTextureData = new CustomTextureData.LightmapMarker();
            } else {
                customTextureData = new CustomTextureData.ResourceData(parts[0], parts[1]);
            }
        } else {
            // TODO: Make sure the resulting path is within the shaderpack?
            if (path.startsWith("/")) {
                // NB: This does not guarantee the resulting path is in the shaderpack as a double slash could be used,
                // this just fixes shaderpacks like Continuum 2.0.4 that use a leading slash in texture paths
                path = path.substring(1);
            }

            boolean blur = false;
            boolean clamp = false;

            String mcMetaPath = path + ".mcmeta";
            Path mcMetaResolvedPath = root.resolve(mcMetaPath);

            if (Files.exists(mcMetaResolvedPath)) {
                try {
                    JsonObject meta = loadMcMeta(mcMetaResolvedPath);
                    if (meta.get("texture") != null) {
                        if (meta.get("texture").getAsJsonObject().get("blur") != null) {
                            blur = meta.get("texture").getAsJsonObject().get("blur").getAsBoolean();
                        }
                        if (meta.get("texture").getAsJsonObject().get("clamp") != null) {
                            clamp = meta.get("texture").getAsJsonObject().get("clamp").getAsBoolean();
                        }
                    }
                } catch (IOException e) {
                    Iris.logger.error("Unable to read the custom texture mcmeta at " + mcMetaPath + ", ignoring: " + e);
                }
            }

            byte[] content = Files.readAllBytes(root.resolve(path));

            customTextureData = new CustomTextureData.PngData(new TextureFilteringData(blur, clamp), content);
        }
        return customTextureData;
    }

    private JsonObject loadMcMeta(Path mcMetaPath) throws IOException, JsonParseException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(Files.newInputStream(mcMetaPath), StandardCharsets.UTF_8))) {
            JsonReader jsonReader = new JsonReader(reader);
            return GSON.getAdapter(JsonObject.class).read(jsonReader);
        }
    }

    public ProgramSet getProgramSet(NamespacedId dimension) {
        ProgramSetInterface overrides;

        overrides = this.overrides.computeIfAbsent(dimension, dim -> {
            if (dimensionMap.containsKey(dimension)) {
                String name = dimensionMap.get(dimension);
                if (dimensionIds.contains(name)) {
                    return new ProgramSet(AbsolutePackPath.fromAbsolutePath("/" + name), sourceProvider, shaderProperties, this);
                } else {
                    Iris.logger.error("Attempted to load dimension folder " + name + " for dimension " + dimension + ", but it does not exist!");
                    return ProgramSetInterface.Empty.INSTANCE;
                }
            } else {
                return ProgramSetInterface.Empty.INSTANCE;
            }
        });

        // NB: If a dimension overrides directory is present, none of the files from the parent directory are "merged"
        //     into the override. Rather, we act as if the overrides directory contains a completely different set of
        //     shader programs unrelated to that of the base shader pack.
        //
        //     This makes sense because if base defined a composite pass and the override didn't, it would make it
        //     impossible to "un-define" the composite pass. It also removes a lot of complexity related to "merging"
        //     program sets. At the same time, this might be desired behavior by shader pack authors. It could make
        //     sense to bring it back as a configurable option, and have a more maintainable set of code backing it.
        if (overrides instanceof ProgramSet) {
            return (ProgramSet) overrides;
        } else {
            return base;
        }
    }

    public IdMap getIdMap() {
        return idMap;
    }

    public EnumMap<TextureStage, Object2ObjectMap<String, CustomTextureData>> getCustomTextureDataMap() {
        return customTextureDataMap;
    }

    public Optional<CustomTextureData> getCustomNoiseTexture() {
        return Optional.ofNullable(customNoiseTexture);
    }

    public List<ImageInformation> getIrisCustomImages() {
        return irisCustomImages;
    }

    public LanguageMap getLanguageMap() {
        return languageMap;
    }

    public ShaderPackOptions getShaderPackOptions() {
        return shaderPackOptions;
    }

    public OptionMenuContainer getMenuContainer() {
        return menuContainer;
    }

    /**
     * Evaluates the simple boolean expressions used by shader-pack
     * {@code program.<name>.enabled=...} conditions. Supports {@code !}, {@code &&},
     * {@code ||}, parentheses, {@code true}/{@code false} and option identifiers.
     * Anything it does not understand falls back to the historic single-option
     * lookup, so packs with unusual expressions keep their previous behaviour.
     */
    private static boolean iris$evaluateCondition(OptionValues values, String condition) {
        String expression = condition.trim();

        if (expression.isEmpty()) {
            return false;
        }

        if ("true".equalsIgnoreCase(expression)) {
            return true;
        }

        if ("false".equalsIgnoreCase(expression)) {
            return false;
        }

        int split = iris$findTopLevelOperator(expression, "||");

        if (split >= 0) {
            return iris$evaluateCondition(values, expression.substring(0, split))
                    || iris$evaluateCondition(values, expression.substring(split + 2));
        }

        split = iris$findTopLevelOperator(expression, "&&");

        if (split >= 0) {
            return iris$evaluateCondition(values, expression.substring(0, split))
                    && iris$evaluateCondition(values, expression.substring(split + 2));
        }

        if (expression.startsWith("!")) {
            return !iris$evaluateCondition(values, expression.substring(1));
        }

        if (expression.startsWith("(") && iris$isWrappedInParentheses(expression)) {
            return iris$evaluateCondition(values, expression.substring(1, expression.length() - 1));
        }

        return values.getBooleanValueOrDefault(expression);
    }

    private static int iris$findTopLevelOperator(String expression, String operator) {
        int depth = 0;

        for (int i = 0; i <= expression.length() - operator.length(); i++) {
            char c = expression.charAt(i);

            if (c == '(') {
                depth++;
            } else if (c == ')') {
                depth--;
            } else if (depth == 0 && expression.startsWith(operator, i)) {
                return i;
            }
        }

        return -1;
    }

    private static boolean iris$isWrappedInParentheses(String expression) {
        int depth = 0;

        for (int i = 0; i < expression.length(); i++) {
            char c = expression.charAt(i);

            if (c == '(') {
                depth++;
            } else if (c == ')') {
                depth--;

                if (depth < 0) {
                    return false;
                }

                if (depth == 0 && i != expression.length() - 1) {
                    return false;
                }
            }
        }

        return depth == 0;
    }
}
