package net.coderbot.iris.shaderpack;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import it.unimi.dsi.fastutil.objects.*;
import net.coderbot.iris.Iris;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gl.blending.*;
import net.coderbot.iris.gl.image.ImageInformation;
import net.coderbot.iris.gl.image.TextureType;
import net.coderbot.iris.gl.texture.InternalTextureFormat;
import net.coderbot.iris.gl.texture.PixelFormat;
import net.coderbot.iris.gl.texture.PixelType;
import net.coderbot.iris.gl.texture.TextureScaleOverride;
import net.coderbot.iris.shaderpack.option.ShaderPackOptions;
import net.coderbot.iris.shaderpack.preprocessor.PropertiesPreprocessor;
import net.coderbot.iris.shaderpack.texture.TextureStage;
import net.coderbot.iris.uniforms.custom.CustomUniforms;

import java.io.IOException;
import java.io.StringReader;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The parsed representation of the shaders.properties file. This class is not meant to be stored permanently, rather
 * it merely exists as an intermediate step until we build up PackDirectives and ProgramDirectives objects from the
 * values in here & the values parsed from shader source code.
 */
public class ShaderProperties {
    private final Map<String, List<String>> profiles = new LinkedHashMap<>();
    private final Map<String, List<String>> subScreenOptions = new HashMap<>();
    private final Map<String, Integer> subScreenColumnCount = new HashMap<>();
    // TODO: private Map<String, String> optifineVersionRequirements;
    private final CustomUniforms.Builder customUniforms = new CustomUniforms.Builder();
    private final Object2ObjectMap<String, AlphaTestOverride> alphaTestOverrides = new Object2ObjectOpenHashMap<>();
    private final Object2FloatMap<String> viewportScaleOverrides = new Object2FloatOpenHashMap<>();
    private final Object2ObjectMap<String, TextureScaleOverride> textureScaleOverrides = new Object2ObjectOpenHashMap<>();
    private final Object2ObjectMap<String, BlendModeOverride> blendModeOverrides = new Object2ObjectOpenHashMap<>();
    private final Object2ObjectMap<String, ArrayList<BufferBlendInformation>> bufferBlendOverrides = new Object2ObjectOpenHashMap<>();
    private final EnumMap<TextureStage, Object2ObjectMap<String, String>> customTextures = new EnumMap<>(TextureStage.class);
    private final List<ImageInformation> irisCustomImages = new ArrayList<>();
    private final Object2ObjectMap<String, Object2BooleanMap<String>> explicitFlips = new Object2ObjectOpenHashMap<>();
    private CloudSetting cloudSetting = CloudSetting.DEFAULT;
    private OptionalBoolean oldHandLight = OptionalBoolean.DEFAULT;
    private OptionalBoolean dynamicHandLight = OptionalBoolean.DEFAULT;
    private OptionalBoolean supportsColorCorrection = OptionalBoolean.DEFAULT;
    private OptionalBoolean oldLighting = OptionalBoolean.DEFAULT;
    private OptionalBoolean shadowTerrain = OptionalBoolean.DEFAULT;
    private OptionalBoolean shadowTranslucent = OptionalBoolean.DEFAULT;
    private OptionalBoolean shadowEntities = OptionalBoolean.DEFAULT;
    private OptionalBoolean shadowPlayer = OptionalBoolean.DEFAULT;
    private OptionalBoolean shadowBlockEntities = OptionalBoolean.DEFAULT;
    private OptionalBoolean underwaterOverlay = OptionalBoolean.DEFAULT;
    private OptionalBoolean sun = OptionalBoolean.DEFAULT;
    private OptionalBoolean moon = OptionalBoolean.DEFAULT;
    private OptionalBoolean vignette = OptionalBoolean.DEFAULT;
    private OptionalBoolean backFaceSolid = OptionalBoolean.DEFAULT;
    private OptionalBoolean backFaceCutout = OptionalBoolean.DEFAULT;
    private OptionalBoolean backFaceCutoutMipped = OptionalBoolean.DEFAULT;
    private OptionalBoolean backFaceTranslucent = OptionalBoolean.DEFAULT;
    private OptionalBoolean rainDepth = OptionalBoolean.DEFAULT;
    private OptionalBoolean concurrentCompute = OptionalBoolean.DEFAULT;
    private OptionalBoolean beaconBeamDepth = OptionalBoolean.DEFAULT;
    private OptionalBoolean separateAo = OptionalBoolean.DEFAULT;
    private OptionalBoolean frustumCulling = OptionalBoolean.DEFAULT;
    // Not an OptionalBoolean: `shadow.culling` has a third value, `reversed`. See ShadowCullState.
    private ShadowCullState shadowCulling = ShadowCullState.DEFAULT;
    private final OptionalBoolean shadowEnabled = OptionalBoolean.DEFAULT;
    private ParticleRenderingSettings particleRenderingSettings = ParticleRenderingSettings.UNSET;
    private OptionalBoolean prepareBeforeShadow = OptionalBoolean.DEFAULT;
    private List<String> sliderOptions = new ArrayList<>();
    private List<String> mainScreenOptions = null;
    private Integer mainScreenColumnCount = null;
    private String noiseTexturePath = null;
    private final Object2ObjectMap<String, String> conditionallyEnabledPrograms = new Object2ObjectOpenHashMap<>();
    private List<String> requiredFeatureFlags = new ArrayList<>();
    private List<String> optionalFeatureFlags = new ArrayList<>();

    private ShaderProperties() {
        // empty
    }

    // TODO: Is there a better solution than having ShaderPack pass a root path to ShaderProperties to be able to read textures?
    public ShaderProperties(String contents, ShaderPackOptions shaderPackOptions, Iterable<StringPair> environmentDefines) {
        String preprocessedContents = PropertiesPreprocessor.preprocessSource(contents, shaderPackOptions, environmentDefines);

        Properties preprocessed = new OrderBackedProperties();
        Properties original = new OrderBackedProperties();
        try {
            preprocessed.load(new StringReader(preprocessedContents));
            original.load(new StringReader(contents));
        } catch (IOException e) {
            Iris.logger.error("Error loading shaders.properties!", e);
        }

        preprocessed.forEach((keyObject, valueObject) -> {
            String key = (String) keyObject;
            String value = (String) valueObject;

            if ("texture.noise".equals(key)) {
                noiseTexturePath = value;
                return;
            }

            if ("clouds".equals(key)) {
                if ("off".equals(value)) {
                    cloudSetting = CloudSetting.OFF;
                } else if ("fast".equals(value)) {
                    cloudSetting = CloudSetting.FAST;
                } else if ("fancy".equals(value)) {
                    cloudSetting = CloudSetting.FANCY;
                } else {
                    Iris.logger.error("Unrecognized clouds setting: " + value);
                }
            }

            // `shadow.culling` is one of the few non-boolean "boolean" keys: OptiFine accepts
            // true / false / reversed. Parsed here rather than through handleBooleanDirective so
            // that `reversed` reaches ReversedAdvancedShadowCullingFrustum instead of being
            // rejected and falling back to the distance-only box. Same mapping as modern Oculus,
            // ShaderProperties.java:179-189.
            if ("shadow.culling".equals(key)) {
                if ("false".equals(value)) {
                    shadowCulling = ShadowCullState.DISTANCE;
                } else if ("true".equals(value)) {
                    shadowCulling = ShadowCullState.ADVANCED;
                } else if ("reversed".equals(value)) {
                    shadowCulling = ShadowCullState.REVERSED;
                } else {
                    Iris.logger.error("Unrecognized shadow culling setting: " + value);
                }
            }

            handleBooleanDirective(key, value, "oldHandLight", bool -> oldHandLight = bool);
            handleBooleanDirective(key, value, "dynamicHandLight", bool -> dynamicHandLight = bool);
            handleBooleanDirective(key, value, "oldLighting", bool -> oldLighting = bool);
            handleBooleanDirective(key, value, "shadowTerrain", bool -> shadowTerrain = bool);
            handleBooleanDirective(key, value, "shadowTranslucent", bool -> shadowTranslucent = bool);
            handleBooleanDirective(key, value, "shadowEntities", bool -> shadowEntities = bool);
            handleBooleanDirective(key, value, "shadowPlayer", bool -> shadowPlayer = bool);
            handleBooleanDirective(key, value, "shadowBlockEntities", bool -> shadowBlockEntities = bool);
            handleBooleanDirective(key, value, "underwaterOverlay", bool -> underwaterOverlay = bool);
            handleBooleanDirective(key, value, "sun", bool -> sun = bool);
            handleBooleanDirective(key, value, "moon", bool -> moon = bool);
            handleBooleanDirective(key, value, "vignette", bool -> vignette = bool);
            handleBooleanDirective(key, value, "backFace.solid", bool -> backFaceSolid = bool);
            handleBooleanDirective(key, value, "backFace.cutout", bool -> backFaceCutout = bool);
            handleBooleanDirective(key, value, "backFace.cutoutMipped", bool -> backFaceCutoutMipped = bool);
            handleBooleanDirective(key, value, "backFace.translucent", bool -> backFaceTranslucent = bool);
            handleBooleanDirective(key, value, "rain.depth", bool -> rainDepth = bool);
            handleBooleanDirective(key, value, "allowConcurrentCompute", bool -> concurrentCompute = bool);
            handleBooleanDirective(key, value, "beacon.beam.depth", bool -> beaconBeamDepth = bool);
            handleBooleanDirective(key, value, "separateAo", bool -> separateAo = bool);
            handleBooleanDirective(key, value, "frustum.culling", bool -> frustumCulling = bool);
            handleBooleanDirective(key, value, "particles.before.deferred", bool -> {
                if (bool.orElse(false) && particleRenderingSettings == ParticleRenderingSettings.UNSET) {
                    particleRenderingSettings = ParticleRenderingSettings.BEFORE;
                }
            });
            handleBooleanDirective(key, value, "prepareBeforeShadow", bool -> prepareBeforeShadow = bool);
            handleBooleanDirective(key, value, "supportsColorCorrection", bool -> supportsColorCorrection = bool);

            if (key.startsWith("particles.ordering")) {
                particleRenderingSettings = ParticleRenderingSettings.fromString(value.trim().toUpperCase(Locale.US));
            }

            // TODO: Min optifine versions, shader options layout / appearance / profiles

            // Custom uniforms / variables, mirroring Oculus' ShaderProperties parsing.
            // Java Properties has already folded backslash line continuations, which packs such
            // as Mellow and E-LITE rely on.
            handlePassDirective("variable.", key, value, pass -> {
                String[] parts = pass.split("\\.");

                if (parts.length != 2) {
                    Iris.logger.warn("Custom variables should take the form of `variable.<type>.<name> = <expression>. Ignoring " + key);
                    return;
                }

                customUniforms.addVariable(parts[0], parts[1],
                        PropertiesPreprocessor.preprocessExpression(value, environmentDefines), false);
            });

            handlePassDirective("uniform.", key, value, pass -> {
                String[] parts = pass.split("\\.");

                if (parts.length != 2) {
                    Iris.logger.warn("Custom uniforms should take the form of `uniform.<type>.<name> = <expression>. Ignoring " + key);
                    return;
                }

                customUniforms.addVariable(parts[0], parts[1],
                        PropertiesPreprocessor.preprocessExpression(value, environmentDefines), true);
            });

            handlePassDirective("scale.", key, value, pass -> {
                float scale;

                try {
                    scale = Float.parseFloat(value);
                } catch (NumberFormatException e) {
                    Iris.logger.error("Unable to parse scale directive for " + pass + ": " + value, e);
                    return;
                }

                viewportScaleOverrides.put(pass, scale);
            });

            handlePassDirective("size.buffer.", key, value, pass -> {
                String[] parts = value.split(" ");

                if (parts.length != 2) {
                    Iris.logger.error("Unable to parse size.buffer directive for " + pass + ": " + value);
                    return;
                }

                textureScaleOverrides.put(pass, new TextureScaleOverride(parts[0], parts[1]));
            });

            handlePassDirective("alphaTest.", key, value, pass -> {
                if ("off".equals(value)) {
                    alphaTestOverrides.put(pass, AlphaTestOverride.OFF);
                    return;
                }

                String[] parts = value.split(" ");

                if (parts.length > 2) {
                    Iris.logger.warn("Weird alpha test directive for " + pass + " contains more parts than we expected: " + value);
                } else if (parts.length < 2) {
                    Iris.logger.error("Invalid alpha test directive for " + pass + ": " + value);
                    return;
                }

                Optional<AlphaTestFunction> function = AlphaTestFunction.fromString(parts[0]);

                if (!function.isPresent()) {
                    Iris.logger.error("Unable to parse alpha test directive for " + pass + ", unknown alpha test function " + parts[0] + ": " + value);
                    return;
                }

                float reference;

                try {
                    reference = Float.parseFloat(parts[1]);
                } catch (NumberFormatException e) {
                    Iris.logger.error("Unable to parse alpha test directive for " + pass + ": " + value, e);
                    return;
                }

                alphaTestOverrides.put(pass, new AlphaTestOverride(new AlphaTest(function.get(), reference)));
            });

            handlePassDirective("blend.", key, value, pass -> {
                if (pass.contains(".")) {

                    if (!IrisRenderSystem.supportsBufferBlending()) {
                        throw new RuntimeException("Buffer blending is not supported on this platform, however it was attempted to be used!");
                    }

                    String[] parts = pass.split("\\.");
                    int index = PackRenderTargetDirectives.LEGACY_RENDER_TARGETS.indexOf(parts[1]);

                    if (index == -1 && parts[1].startsWith("colortex")) {
                        String id = parts[1].substring("colortex".length());

                        try {
                            index = Integer.parseInt(id);
                        } catch (NumberFormatException e) {
                            throw new RuntimeException("Failed to parse buffer blend!", e);
                        }
                    }

                    if (index == -1) {
                        throw new RuntimeException("Failed to parse buffer blend! index = " + index);
                    }

                    if ("off".equals(value)) {
                        bufferBlendOverrides.computeIfAbsent(parts[0], list -> new ArrayList<>()).add(new BufferBlendInformation(index, null));
                        return;
                    }

                    String[] modeArray = value.split(" ");
                    int[] modes = new int[modeArray.length];

                    int i = 0;
                    for (String modeName : modeArray) {
                        modes[i] = BlendModeFunction.fromString(modeName).get().getGlId();
                        i++;
                    }

                    bufferBlendOverrides.computeIfAbsent(parts[0], list -> new ArrayList<>()).add(new BufferBlendInformation(index, new BlendMode(modes[0], modes[1], modes[2], modes[3])));

                    return;
                }

                if ("off".equals(value)) {
                    blendModeOverrides.put(pass, BlendModeOverride.OFF);
                    return;
                }

                String[] modeArray = value.split(" ");
                int[] modes = new int[modeArray.length];

                int i = 0;
                for (String modeName : modeArray) {
                    modes[i] = BlendModeFunction.fromString(modeName).get().getGlId();
                    i++;
                }

                blendModeOverrides.put(pass, new BlendModeOverride(new BlendMode(modes[0], modes[1], modes[2], modes[3])));
            });

            handleProgramEnabledDirective("program.", key, value, program -> {
                conditionallyEnabledPrograms.put(program, value);
            });

            handleTwoArgDirective("texture.", key, value, (stageName, samplerName) -> {
                String[] parts = value.split(" ");

                // TODO: Support raw textures
                if (parts.length > 1) {
                    Iris.logger.warn("Custom texture directive for stage " + stageName + ", sampler " + samplerName + " contains more parts than we expected: " + value);
                    return;
                }

                Optional<TextureStage> optionalTextureStage = TextureStage.parse(stageName);

                if (!optionalTextureStage.isPresent()) {
                    Iris.logger.warn("Unknown texture stage " + "\"" + stageName + "\"," + " ignoring custom texture directive for " + key);
                    return;
                }

                TextureStage stage = optionalTextureStage.get();

                customTextures.computeIfAbsent(stage, _stage -> new Object2ObjectOpenHashMap<>())
                        .put(samplerName, value);
            });

            handlePassDirective("image.", key, value, imageName -> {
                String[] parts = value.trim().split("\\s+");
                String key2 = imageName;

                if (irisCustomImages.size() > 15) {
                    Iris.logger.error("Only up to 16 images are allowed, but tried to add another image! " + key);
                    return;
                }

                if (parts.length < 6) {
                    Iris.logger.error("Unknown image type! " + key2 + " = " + value);
                    return;
                }

                ImageInformation image;

                String samplerName = parts[0];
                if ("none".equals(samplerName)) {
                    samplerName = null;
                }
                PixelFormat format = PixelFormat.fromString(parts[1].toUpperCase(Locale.US)).orElse(null);
                InternalTextureFormat internalFormat = InternalTextureFormat.fromString(parts[2].toUpperCase(Locale.US)).orElse(null);
                PixelType pixelType = PixelType.fromString(parts[3].toUpperCase(Locale.US)).orElse(null);

                if (format == null || internalFormat == null || pixelType == null) {
                    Iris.logger.error("Image " + key2 + " is invalid! Format: " + format + " Internal format: " + internalFormat + " Pixel type: " + pixelType);
                    return;
                }

                boolean clear = Boolean.parseBoolean(parts[4]);

                boolean relative = Boolean.parseBoolean(parts[5]);

                try {
                    if (relative) { // Is relative?
                        if (parts.length < 8) {
                            Iris.logger.error("Unknown image type! " + key2 + " = " + value);
                            return;
                        }

                        float relativeWidth = Float.parseFloat(parts[6]);
                        float relativeHeight = Float.parseFloat(parts[7]);
                        image = new ImageInformation(key2, samplerName, TextureType.TEXTURE_2D, format, internalFormat, pixelType, 0, 0, 0, clear, true, relativeWidth, relativeHeight);
                    } else {
                        TextureType type;
                        int width, height, depth;
                        if (parts.length == 7) {
                            type = TextureType.TEXTURE_1D;
                            width = Integer.parseInt(parts[6]);
                            height = 0;
                            depth = 0;
                        } else if (parts.length == 8) {
                            type = TextureType.TEXTURE_2D;
                            width = Integer.parseInt(parts[6]);
                            height = Integer.parseInt(parts[7]);
                            depth = 0;
                        } else if (parts.length == 9) {
                            type = TextureType.TEXTURE_3D;
                            width = Integer.parseInt(parts[6]);
                            height = Integer.parseInt(parts[7]);
                            depth = Integer.parseInt(parts[8]);
                        } else {
                            Iris.logger.error("Unknown image type! " + key2 + " = " + value);
                            return;
                        }
                        image = new ImageInformation(key2, samplerName, type, format, internalFormat, pixelType, width, height, depth, clear, false, 0, 0);
                    }
                } catch (NumberFormatException e) {
                    Iris.logger.error("Unable to parse image directive for " + key + ": " + value, e);
                    return;
                }

                irisCustomImages.add(image);
            });

            handleTwoArgDirective("flip.", key, value, (pass, buffer) -> {
                handleBooleanValue(key, value, shouldFlip -> {
                    explicitFlips.computeIfAbsent(pass, _pass -> new Object2BooleanOpenHashMap<>())
                            .put(buffer, shouldFlip);
                });
            });


            handleWhitespacedListDirective(key, value, "iris.features.required", options -> requiredFeatureFlags = options);
            handleWhitespacedListDirective(key, value, "iris.features.optional", options -> optionalFeatureFlags = options);

            // TODO: Buffer size directives
            // TODO: Conditional program enabling directives
        });

        // We need to use a non-preprocessed property file here since we don't want any weird preprocessor changes to be applied to the screen/value layout.
        original.forEach((keyObject, valueObject) -> {
            String key = (String) keyObject;
            String value = (String) valueObject;

            // Defining "sliders" multiple times in the properties file will only result in
            // the last definition being used, should be tested if behavior matches OptiFine
            handleWhitespacedListDirective(key, value, "sliders", sliders -> sliderOptions = sliders);
            handlePrefixedWhitespacedListDirective("profile.", key, value, profiles::put);

            if (handleIntDirective(key, value, "screen.columns", columns -> mainScreenColumnCount = columns)) {
                return;
            }

            if (handleAffixedIntDirective("screen.", ".columns", key, value, subScreenColumnCount::put)) {
                return;
            }

            handleWhitespacedListDirective(key, value, "screen", options -> mainScreenOptions = options);
            handlePrefixedWhitespacedListDirective("screen.", key, value, subScreenOptions::put);
        });
    }

    private static void handleBooleanValue(String key, String value, BooleanConsumer handler) {
        if ("true".equals(value)) {
            handler.accept(true);
        } else if ("false".equals(value)) {
            handler.accept(false);
        } else {
            Iris.logger.warn("Unexpected value for boolean key " + key + " in shaders.properties: got " + value + ", but expected either true or false");
        }
    }

    private static void handleBooleanDirective(String key, String value, String expectedKey, Consumer<OptionalBoolean> handler) {
        if (!expectedKey.equals(key)) {
            return;
        }

        if ("true".equals(value)) {
            handler.accept(OptionalBoolean.TRUE);
        } else if ("false".equals(value)) {
            handler.accept(OptionalBoolean.FALSE);
        } else {
            Iris.logger.warn("Unexpected value for boolean key " + key + " in shaders.properties: got " + value + ", but expected either true or false");
        }
    }

    private static boolean handleIntDirective(String key, String value, String expectedKey, Consumer<Integer> handler) {
        if (!expectedKey.equals(key)) {
            return false;
        }

        try {
            int result = Integer.parseInt(value);

            handler.accept(result);
        } catch (NumberFormatException nex) {
            Iris.logger.warn("Unexpected value for integer key " + key + " in shaders.properties: got " + value + ", but expected an integer");
        }

        return true;
    }

    private static boolean handleAffixedIntDirective(String prefix, String suffix, String key, String value, BiConsumer<String, Integer> handler) {
        if (key.startsWith(prefix) && key.endsWith(suffix)) {
            int substrBegin = prefix.length();
            int substrEnd = key.length() - suffix.length();

            if (substrEnd <= substrBegin) {
                return false;
            }

            String affixStrippedKey = key.substring(substrBegin, substrEnd);

            try {
                int result = Integer.parseInt(value);

                handler.accept(affixStrippedKey, result);
            } catch (NumberFormatException nex) {
                Iris.logger.warn("Unexpected value for integer key " + key + " in shaders.properties: got " + value + ", but expected an integer");
            }

            return true;
        }

        return false;
    }

    private static void handlePassDirective(String prefix, String key, String value, Consumer<String> handler) {
        if (key.startsWith(prefix)) {
            String pass = key.substring(prefix.length());

            handler.accept(pass);
        }
    }

    private static void handleProgramEnabledDirective(String prefix, String key, String value, Consumer<String> handler) {
        if (key.startsWith(prefix)) {
            String program = key.substring(prefix.length(), key.indexOf(".", prefix.length()));

            handler.accept(program);
        }
    }

    private static void handleWhitespacedListDirective(String key, String value, String expectedKey, Consumer<List<String>> handler) {
        if (!expectedKey.equals(key)) {
            return;
        }

        String[] elements = value.split(" +");

        handler.accept(Arrays.asList(elements));
    }

    private static void handlePrefixedWhitespacedListDirective(String prefix, String key, String value, BiConsumer<String, List<String>> handler) {
        if (key.startsWith(prefix)) {
            String prefixStrippedKey = key.substring(prefix.length());
            String[] elements = value.split(" +");

            handler.accept(prefixStrippedKey, Arrays.asList(elements));
        }
    }

    private static void handleTwoArgDirective(String prefix, String key, String value, BiConsumer<String, String> handler) {
        if (key.startsWith(prefix)) {
            int endOfPassIndex = key.indexOf(".", prefix.length());
            String stage = key.substring(prefix.length(), endOfPassIndex);
            String sampler = key.substring(endOfPassIndex + 1);

            handler.accept(stage, sampler);
        }
    }

    public static ShaderProperties empty() {
        return new ShaderProperties();
    }

    public CloudSetting getCloudSetting() {
        return cloudSetting;
    }

    public OptionalBoolean getOldHandLight() {
        return oldHandLight;
    }

    public OptionalBoolean getDynamicHandLight() {
        return dynamicHandLight;
    }

    public OptionalBoolean getOldLighting() {
        return oldLighting;
    }

    public OptionalBoolean getShadowTerrain() {
        return shadowTerrain;
    }

    public OptionalBoolean getShadowTranslucent() {
        return shadowTranslucent;
    }

    public OptionalBoolean getShadowEntities() {
        return shadowEntities;
    }

    public OptionalBoolean getShadowPlayer() {
        return shadowPlayer;
    }

    public OptionalBoolean getShadowBlockEntities() {
        return shadowBlockEntities;
    }

    public OptionalBoolean getUnderwaterOverlay() {
        return underwaterOverlay;
    }

    public OptionalBoolean getSun() {
        return sun;
    }

    public OptionalBoolean getMoon() {
        return moon;
    }

    public OptionalBoolean getVignette() {
        return vignette;
    }

    public OptionalBoolean getBackFaceSolid() {
        return backFaceSolid;
    }

    public OptionalBoolean getBackFaceCutout() {
        return backFaceCutout;
    }

    public OptionalBoolean getBackFaceCutoutMipped() {
        return backFaceCutoutMipped;
    }

    public OptionalBoolean getBackFaceTranslucent() {
        return backFaceTranslucent;
    }

    public OptionalBoolean getRainDepth() {
        return rainDepth;
    }

    public OptionalBoolean getBeaconBeamDepth() {
        return beaconBeamDepth;
    }

    public OptionalBoolean getSeparateAo() {
        return separateAo;
    }

    public OptionalBoolean getFrustumCulling() {
        return frustumCulling;
    }

    public ShadowCullState getShadowCulling() {
        return shadowCulling;
    }

    public OptionalBoolean getShadowEnabled() {
        return shadowEnabled;
    }

    public ParticleRenderingSettings getParticleRenderingSettings() {
        return particleRenderingSettings;
    }

    public OptionalBoolean getConcurrentCompute() {
        return concurrentCompute;
    }

    public OptionalBoolean getPrepareBeforeShadow() {
        return prepareBeforeShadow;
    }

    public Object2ObjectMap<String, AlphaTestOverride> getAlphaTestOverrides() {
        return alphaTestOverrides;
    }

    public Object2FloatMap<String> getViewportScaleOverrides() {
        return viewportScaleOverrides;
    }

    public Object2ObjectMap<String, TextureScaleOverride> getTextureScaleOverrides() {
        return textureScaleOverrides;
    }

    public Object2ObjectMap<String, BlendModeOverride> getBlendModeOverrides() {
        return blendModeOverrides;
    }

    public Object2ObjectMap<String, ArrayList<BufferBlendInformation>> getBufferBlendOverrides() {
        return bufferBlendOverrides;
    }

    public EnumMap<TextureStage, Object2ObjectMap<String, String>> getCustomTextures() {
        return customTextures;
    }

    public List<ImageInformation> getIrisCustomImages() {
        return irisCustomImages;
    }

    public Optional<String> getNoiseTexturePath() {
        return Optional.ofNullable(noiseTexturePath);
    }

    public Object2ObjectMap<String, String> getConditionallyEnabledPrograms() {
        return conditionallyEnabledPrograms;
    }

    public List<String> getSliderOptions() {
        return sliderOptions;
    }

    public Map<String, List<String>> getProfiles() {
        return profiles;
    }

    public Optional<List<String>> getMainScreenOptions() {
        return Optional.ofNullable(mainScreenOptions);
    }

    public Map<String, List<String>> getSubScreenOptions() {
        return subScreenOptions;
    }

    public Optional<Integer> getMainScreenColumnCount() {
        return Optional.ofNullable(mainScreenColumnCount);
    }

    public Map<String, Integer> getSubScreenColumnCount() {
        return subScreenColumnCount;
    }

    public Object2ObjectMap<String, Object2BooleanMap<String>> getExplicitFlips() {
        return explicitFlips;
    }

    public List<String> getRequiredFeatureFlags() {
        return requiredFeatureFlags;
    }

    public List<String> getOptionalFeatureFlags() {
        return optionalFeatureFlags;
    }

    public OptionalBoolean supportsColorCorrection() {
        return supportsColorCorrection;
    }

    public CustomUniforms.Builder getCustomUniforms() {
        return customUniforms;
    }
}
