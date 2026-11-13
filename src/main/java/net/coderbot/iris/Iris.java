package net.coderbot.iris;

import com.google.common.base.Throwables;
import io.github.singlerr.TextComponentExtension;
import lombok.experimental.ExtensionMethod;
import net.coderbot.iris.config.IrisConfig;
import net.coderbot.iris.features.FeatureFlags;
import net.coderbot.iris.gl.GLDebug;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gl.shader.StandardMacros;
import net.coderbot.iris.gbuffer_overrides.state.StateTracker;
import net.coderbot.iris.gui.FeatureMissingErrorScreen;
import net.coderbot.iris.gui.screen.ShaderPackScreen;
import net.coderbot.iris.pipeline.DeferredWorldRenderingPipeline;
import net.coderbot.iris.pipeline.FixedFunctionWorldRenderingPipeline;
import net.coderbot.iris.pipeline.PipelineManager;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.coderbot.iris.shaderpack.DimensionId;
import net.coderbot.iris.shaderpack.OptionalBoolean;
import net.coderbot.iris.shaderpack.ProgramSet;
import net.coderbot.iris.shaderpack.ShaderPack;
import net.coderbot.iris.shaderpack.UnsupportedFeaturesException;
import net.coderbot.iris.shaderpack.discovery.ShaderpackDirectoryManager;
import net.coderbot.iris.shaderpack.materialmap.NamespacedId;
import net.coderbot.iris.shaderpack.option.OptionSet;
import net.coderbot.iris.shaderpack.option.Profile;
import net.coderbot.iris.shaderpack.option.values.MutableOptionValues;
import net.coderbot.iris.shaderpack.option.values.OptionValues;
import net.coderbot.iris.shadows.ShadowRenderingState;
import net.coderbot.iris.texture.pbr.PBRTextureManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.launchwrapper.Launch;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.DimensionType;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.FMLLaunchHandler;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.*;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.stream.Stream;
import java.util.stream.Collectors;
import java.util.zip.ZipError;
import java.util.zip.ZipException;

@ExtensionMethod({TextComponentExtension.class})
@Mod(modid = Iris.MODID, guiFactory = "net.coderbot.iris.gui.OculusGuiFactory")
public class Iris {
    public static final String MODID = "oculus";

    /**
     * The user-facing name of the mod. Moved into a constant to facilitate
     * easy branding changes (for forks). You'll still need to change this
     * separately in mixin plugin classes & the language files.
     */
    public static final String MODNAME = "Oculus";

    public static final IrisLogging logger = new IrisLogging(MODNAME);
    private static final Map<String, String> shaderPackOptionQueue = new HashMap<>();
    public static NamespacedId lastDimension = null;
    private static Path shaderpacksDirectory;
    private static ShaderpackDirectoryManager shaderpacksDirectoryManager;
    private static ShaderPack currentPack;
    private static String currentPackName;
    private static boolean initialized;
    private static PipelineManager pipelineManager;
    private static IrisConfig irisConfig;
    private static FileSystem zipFileSystem;
    private static KeyBinding reloadKeybind;
    private static KeyBinding toggleShadersKeybind;
    private static KeyBinding shaderpackScreenKeybind;
    // Flag variable used when reloading
    // Used in favor of queueDefaultShaderPackOptionValues() for resetting as the
    // behavior is more concrete and therefore is more likely to repair a user's issues
    private static boolean resetShaderPackOptions = false;
    private static String IRIS_VERSION;
    private static boolean fallback;

    // Screen queued by the pack-rejection path; displayed from ClientTickEvent so that the
    // screen which triggered the reload has already finished its onGuiClosed().
    private static GuiScreen pendingErrorScreen;

    public Iris() {
    }

    /**
     * Called once RenderSystem#initRenderer has completed. This means that we can safely access OpenGL.
     */
    public static void onRenderSystemInit() {
        if (!initialized) {
            Iris.logger.warn("Iris::onRenderSystemInit was called, but Iris::onEarlyInitialize was not called." +
                    " Trying to avoid a crash but this is an odd state.");
            return;
        }

        setDebug(irisConfig.areDebugOptionsEnabled());

        PBRTextureManager.INSTANCE.init();

        // Only load the shader pack when we can access OpenGL
        loadShaderpack();
    }

    /**
     * Called when the title screen is initialized for the first time.
     */
    public static void onLoadingComplete() {
        if (!initialized) {
            Iris.logger.warn("Iris::onLoadingComplete was called, but Iris::onEarlyInitialize was not called." +
                    " Trying to avoid a crash but this is an odd state.");
            return;
        }

        // Initialize the pipeline now so that we don't increase world loading time. Just going to guess that
        // the player is in the overworld.
        // See: https://github.com/IrisShaders/Iris/issues/323
        lastDimension = DimensionId.OVERWORLD;
        Iris.getPipelineManager().preparePipeline(DimensionId.OVERWORLD);
    }

    public static void handleKeybinds(Minecraft minecraft) {
        if (reloadKeybind == null) {
            if (!initialized) {
                return;
            }
            return;
        }
        if (reloadKeybind.isPressed()) {
            try {
                reload();

                if (minecraft.player != null) {
                    minecraft.player.sendStatusMessage(new TextComponentTranslation("iris.shaders.reloaded"), false);
                }

            } catch (Exception e) {
                logger.error("Error while reloading Shaders for " + MODNAME + "!", e);

                if (minecraft.player != null) {
                    minecraft.player.sendStatusMessage(new TextComponentTranslation("iris.shaders.reloaded.failure", Throwables.getRootCause(e).getMessage()).withStyle(TextFormatting.RED), false);
                }
            }
        } else if (toggleShadersKeybind.isPressed()) {
            try {
                toggleShaders(minecraft, !irisConfig.areShadersEnabled());
            } catch (Exception e) {
                logger.error("Error while toggling shaders!", e);

                if (minecraft.player != null) {
                    minecraft.player.sendStatusMessage(new TextComponentTranslation("iris.shaders.toggled.failure", Throwables.getRootCause(e).getMessage()).withStyle(TextFormatting.RED), false);
                }
                setShadersDisabled();
                fallback = true;
            }
        } else if (shaderpackScreenKeybind.isPressed()) {
            minecraft.displayGuiScreen(new ShaderPackScreen(null));
        }
    }

    public static void toggleShaders(Minecraft minecraft, boolean enabled) throws IOException {
        irisConfig.setShadersEnabled(enabled);
        irisConfig.save();

        reload();
        if (minecraft.player != null) {
            minecraft.player.sendStatusMessage(enabled ? new TextComponentTranslation("iris.shaders.toggled", currentPackName) : new TextComponentTranslation("iris.shaders.disabled"), false);
        }
    }

    public static void loadShaderpack() {
        if (irisConfig == null) {
            if (!initialized) {
                throw new IllegalStateException("Iris::loadShaderpack was called, but Iris::onInitializeClient wasn't" +
                        " called yet. How did this happen?");
            } else {
                throw new NullPointerException("Iris.irisConfig was null unexpectedly");
            }
        }

        if (!irisConfig.areShadersEnabled()) {
            logger.info("Shaders are disabled because enableShaders is set to false in oculus.properties");

            setShadersDisabled();

            return;
        }

        // Attempt to load an external shaderpack if it is available
        Optional<String> externalName = irisConfig.getShaderPackName();

        if (!externalName.isPresent()) {
            logger.info("Shaders are disabled because no valid shaderpack is selected");

            setShadersDisabled();

            return;
        }

        if (!loadExternalShaderpack(externalName.get())) {
            logger.warn("Falling back to normal rendering without shaders because the shaderpack could not be loaded");
            setShadersDisabled();
            fallback = true;
        }
    }

    private static boolean loadExternalShaderpack(String name) {
        Path shaderPackRoot;
        Path shaderPackConfigTxt;

        try {
            shaderPackRoot = getShaderpacksDirectory().resolve(name);
            shaderPackConfigTxt = getShaderpacksDirectory().resolve(name + ".txt");
        } catch (InvalidPathException e) {
            logger.error("Failed to load the shaderpack \"{}\" because it contains invalid characters in its path", name);

            return false;
        }

        if (!isValidShaderpack(shaderPackRoot)) {
            logger.error("Pack \"{}\" is not valid! Can't load it.", name);
            return false;
        }

        Path shaderPackPath;

        if (shaderPackRoot.toString().endsWith(".zip")) {
            Optional<Path> optionalPath;

            try {
                optionalPath = loadExternalZipShaderpack(shaderPackRoot);
            } catch (FileSystemNotFoundException | NoSuchFileException e) {
                logger.error("Failed to load the shaderpack \"{}\" because it does not exist in your shaderpacks folder!", name);

                return false;
            } catch (ZipException e) {
                logger.error("The shaderpack \"{}\" appears to be corrupted, please try downloading it again!", name);

                return false;
            } catch (IOException e) {
                logger.error("Failed to load the shaderpack \"{}\"!", name);
                logger.error("", e);

                closeShaderPackZip();

                return false;
            }

            if (optionalPath.isPresent()) {
                shaderPackPath = optionalPath.get();
            } else {
                logger.error("Could not load the shaderpack \"{}\" because it appears to lack a \"shaders\" directory", name);
                closeShaderPackZip();
                return false;
            }
        } else {
            if (!Files.exists(shaderPackRoot)) {
                logger.error("Failed to load the shaderpack \"{}\" because it does not exist!", name);
                return false;
            }

            // If it's a folder-based shaderpack, just use the shaders subdirectory
            shaderPackPath = shaderPackRoot.resolve("shaders");
        }

        if (!Files.exists(shaderPackPath)) {
            logger.error("Could not load the shaderpack \"{}\" because it appears to lack a \"shaders\" directory", name);
            closeShaderPackZip();
            return false;
        }

        Map<String, String> changedConfigs = tryReadConfigProperties(shaderPackConfigTxt)
                .map(properties -> (Map<String, String>) (Map) properties)
                .orElse(new HashMap<>());

        changedConfigs.putAll(shaderPackOptionQueue);
        clearShaderPackOptionQueue();

        if (resetShaderPackOptions) {
            changedConfigs.clear();
        }
        resetShaderPackOptions = false;

        try {
            currentPack = new ShaderPack(shaderPackPath, changedConfigs, StandardMacros.createStandardEnvironmentDefines());

            MutableOptionValues changedConfigsValues = currentPack.getShaderPackOptions().getOptionValues().mutableCopy();

            // Store changed values from those currently in use by the shader pack
            Properties configsToSave = new Properties();
            changedConfigsValues.getBooleanValues().forEach((k, v) -> configsToSave.setProperty(k, Boolean.toString(v)));
            changedConfigsValues.getStringValues().forEach(configsToSave::setProperty);

            tryUpdateConfigPropertiesFile(shaderPackConfigTxt, configsToSave);
        } catch (UnsupportedFeaturesException e) {
            // Handle rejection only after construction has unwound. Never call reload()
            // from a ShaderPack constructor: that closes a ZIP which is still in use.
            logger.warn("[PACK-REJECTED] {}: {}", name, e.getMessage());
            currentPack = null;
            closeShaderPackZip();
            irisConfig.setShadersEnabled(false);
            try {
                irisConfig.save();
            } catch (IOException saveError) {
                logger.error("Error saving shader configuration after pack rejection", saveError);
            }

            if (Minecraft.getMinecraft().currentScreen instanceof ShaderPackScreen) {
                List<FeatureFlags> flags = e.getFeatureNames().stream()
                        .map(FeatureFlags::getValue).collect(Collectors.toList());
                List<String> humanReadableNames = flags.stream()
                        .map(FeatureFlags::getHumanReadableName).collect(Collectors.toList());

                GuiScreen rejectedFrom = Minecraft.getMinecraft().currentScreen;

                // 1.12.2's displayGuiScreen() calls the current screen's onGuiClosed() before
                // swapping screens, and ShaderPackScreen.onGuiClosed() applies its pending
                // selection by calling reload() again. Opening the error screen synchronously
                // from here therefore re-entered the loader through this same catch until the
                // stack overflowed (crash-2026-11-12_13.10.37-client.txt, 144 cycles).
                // Minecraft.addScheduledTask() is not a deferral either: on the client thread it
                // runs the runnable inline, which reproduced the same cycle 935 times
                // (crash-2026-11-12_14.28.09-client.txt). Defer to ClientTickEvent instead.
                pendingErrorScreen = new FeatureMissingErrorScreen(
                        rejectedFrom,
                        new TextComponentTranslation("iris.unsupported.pack"),
                        new TextComponentTranslation("iris.unsupported.pack.description",
                                FeatureFlags.getInvalidStatus(flags),
                                String.join(", ", humanReadableNames)));
            }
            return false;
        } catch (Exception e) {
            logger.error("Failed to load the shaderpack \"{}\"!", name);
            logger.error("", e);

            currentPack = null;
            closeShaderPackZip();

            return false;
        }

        fallback = false;
        currentPackName = name;

        logger.info("Using shaderpack: " + name);

        return true;
    }

    private static Optional<Path> loadExternalZipShaderpack(Path shaderpackPath) throws IOException {
        FileSystem zipSystem = FileSystems.newFileSystem(shaderpackPath, Iris.class.getClassLoader());
        zipFileSystem = zipSystem;

        // Should only be one root directory for a zip shaderpack
        Path root = zipSystem.getRootDirectories().iterator().next();

        Path potentialShaderDir = zipSystem.getPath("shaders");

        // If the shaders dir was immediately found return it
        // Otherwise, manually search through each directory path until it ends with "shaders"
        if (Files.exists(potentialShaderDir)) {
            return Optional.of(potentialShaderDir);
        }

        // Sometimes shaderpacks have their shaders directory within another folder in the shaderpack
        // For example Sildurs-Vibrant-Shaders.zip/shaders
        // While other packs have Trippy-Shaderpack-master.zip/Trippy-Shaderpack-master/shaders
        // This makes it hard to determine what is the actual shaders dir
        try (Stream<Path> stream = Files.walk(root)) {
            return stream
                    .filter(Files::isDirectory)
                    .filter(path -> path.endsWith("shaders"))
                    .findFirst();
        }
    }

    private static void setShadersDisabled() {
        currentPack = null;
        fallback = false;
        currentPackName = "(off)";

        logger.info("Shaders are disabled");
    }

    private static void setDebug(boolean enable) {
        int success;
        if (enable) {
            success = GLDebug.setupDebugMessageCallback();
        } else {
            //GlDebug.enableDebugCallback(Minecraft.getMinecraft().gameSettings.showDebugInfo, false);
            success = 1;
        }

        logger.info("Debug functionality is " + (enable ? "enabled, logging will be more verbose!" : "disabled."));
        if (Minecraft.getMinecraft().player != null) {
            Minecraft.getMinecraft().player.sendStatusMessage(new TextComponentTranslation(success != 0 ? (enable ? "iris.shaders.debug.enabled" : "iris.shaders.debug.disabled") : "iris.shaders.debug.failure"), false);
            if (success == 2) {
                Minecraft.getMinecraft().player.sendStatusMessage(new TextComponentTranslation("iris.shaders.debug.restart"), false);
            }
        }

        try {
            irisConfig.setDebugEnabled(enable);
            irisConfig.save();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static Optional<Properties> tryReadConfigProperties(Path path) {
        Properties properties = new Properties();

        if (Files.exists(path)) {
            try (InputStream is = Files.newInputStream(path)) {
                // NB: config properties are specified to be encoded with ISO-8859-1 by OptiFine,
                //     so we don't need to do the UTF-8 workaround here.
                properties.load(is);
            } catch (IOException e) {
                // TODO: Better error handling
                return Optional.empty();
            }
        }

        return Optional.of(properties);
    }

    private static void tryUpdateConfigPropertiesFile(Path path, Properties properties) {
        try {
            if (properties.isEmpty()) {
                // Delete the file or don't create it if there are no changed configs
                if (Files.exists(path)) {
                    Files.delete(path);
                }

                return;
            }

            try (OutputStream out = Files.newOutputStream(path)) {
                properties.store(out, null);
            }
        } catch (IOException e) {
            // TODO: Better error handling
        }
    }

    public static boolean isValidToShowPack(Path pack) {
        return Files.isDirectory(pack) || pack.toString().endsWith(".zip");
    }

    public static boolean isValidShaderpack(Path pack) {
        if (Files.isDirectory(pack)) {
            // Sometimes the shaderpack directory itself can be
            // identified as a shader pack due to it containing
            // folders which contain "shaders" folders, this is
            // necessary to check against that
            if (pack.equals(getShaderpacksDirectory())) {
                return false;
            }
            try (Stream<Path> stream = Files.walk(pack)) {
                return stream
                        .filter(Files::isDirectory)
                        // Prevent a pack simply named "shaders" from being
                        // identified as a valid pack
                        .filter(path -> !path.equals(pack))
                        .anyMatch(path -> path.endsWith("shaders"));
            } catch (IOException ignored) {
                // ignored, not a valid shader pack.
            }
        }

        if (pack.toString().endsWith(".zip")) {
            try (FileSystem zipSystem = FileSystems.newFileSystem(pack, Iris.class.getClassLoader())) {
                Path root = zipSystem.getRootDirectories().iterator().next();
                try (Stream<Path> stream = Files.walk(root)) {
                    return stream
                            .filter(Files::isDirectory)
                            .anyMatch(path -> path.endsWith("shaders"));
                }
            } catch (ZipError zipError) {
                // Java 8 seems to throw a ZipError instead of a subclass of IOException
                Iris.logger.warn("The ZIP at " + pack + " is corrupt");
            } catch (IOException ignored) {
                // ignored, not a valid shader pack.
            }
        }

        return false;
    }

    public static Map<String, String> getShaderPackOptionQueue() {
        return shaderPackOptionQueue;
    }

    public static void queueShaderPackOptionsFromProfile(Profile profile) {
        getShaderPackOptionQueue().putAll(profile.optionValues);
    }

    public static void queueShaderPackOptionsFromProperties(Properties properties) {
        queueDefaultShaderPackOptionValues();

        properties.stringPropertyNames().forEach(key ->
                getShaderPackOptionQueue().put(key, properties.getProperty(key)));
    }

    // Used in favor of resetShaderPackOptions as the aforementioned requires the pack to be reloaded
    public static void queueDefaultShaderPackOptionValues() {
        clearShaderPackOptionQueue();

        getCurrentPack().ifPresent(pack -> {
            OptionSet options = pack.getShaderPackOptions().getOptionSet();
            OptionValues values = pack.getShaderPackOptions().getOptionValues();

            options.getStringOptions().forEach((key, mOpt) -> {
                if (values.getStringValue(key).isPresent()) {
                    getShaderPackOptionQueue().put(key, mOpt.getOption().getDefaultValue());
                }
            });
            options.getBooleanOptions().forEach((key, mOpt) -> {
                if (values.getBooleanValue(key) != OptionalBoolean.DEFAULT) {
                    getShaderPackOptionQueue().put(key, Boolean.toString(mOpt.getOption().getDefaultValue()));
                }
            });
        });
    }

    public static void clearShaderPackOptionQueue() {
        getShaderPackOptionQueue().clear();
    }

    public static void resetShaderPackOptionsOnNextReload() {
        resetShaderPackOptions = true;
    }

    public static boolean shouldResetShaderPackOptionsOnNextReload() {
        return resetShaderPackOptions;
    }

    public static void reload() throws IOException {
        // allows shaderpacks to be changed at runtime
        irisConfig.initialize();

        // Destroy all allocated resources
        destroyEverything();

        // Load the new shaderpack
        loadShaderpack();

        // Very important - we need to re-create the pipeline straight away.
        // https://github.com/IrisShaders/Iris/issues/1330
        if (Minecraft.getMinecraft().world != null) {
            Iris.getPipelineManager().preparePipeline(Iris.getCurrentDimension());

            // A reload runs mid-frame, so the GL state left by the last pass of the OLD
            // pipeline survives the swap. A leaked additive blend makes entities glow; a
            // leaked active texture unit makes the player body black or flicker; drawing
            // into a target the same frame still samples produces the stacked bloom layers.
            // Restore the vanilla defaults rather than inheriting whatever was current.
            // Restored 2026-09-27 (R1): dropped from the tree before the b2e622b73 snapshot.
            GlStateManager.disableBlend();
            GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GlStateManager.enableDepth();
            GlStateManager.depthFunc(GL11.GL_LEQUAL);
            GlStateManager.depthMask(true);
            GlStateManager.enableCull();
            GlStateManager.enableAlpha();
            GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
            Minecraft.getMinecraft().getFramebuffer().bindFramebuffer(false);
        }
    }

    /**
     * Destroys and deallocates all created OpenGL resources. Useful as part of a reload.
     */
    private static void destroyEverything() {
        currentPack = null;

        getPipelineManager().destroyPipeline();

        // These are static and outlive destroyPipeline(). Left alone, the new pipeline
        // inherits the sampler state of whichever frame phase the reload happened in, which
        // is what made reload results non-deterministic. Baseline for the world pass: atlas
        // and lightmap present, overlay untracked on 1.12.2.
        // Restored 2026-09-27 (R1): dropped from the tree before the b2e622b73 snapshot.
        StateTracker.INSTANCE.albedoSampler = true;
        StateTracker.INSTANCE.lightmapSampler = true;
        StateTracker.INSTANCE.overlaySampler = false;
        ShadowRenderingState.resetDirectives();

        // Close the zip filesystem that the shaderpack was loaded from
        //
        // This prevents a FileSystemAlreadyExistsException when reloading shaderpacks.
        closeShaderPackZip();
    }

    private static void closeShaderPackZip() {
        FileSystem closing = zipFileSystem;
        zipFileSystem = null;
        if (closing != null) {
            try {
                closing.close();
            } catch (NoSuchFileException e) {
                logger.warn("Failed to close the shaderpack zip when reloading because it was deleted, proceeding anyways.");
            } catch (IOException e) {
                logger.error("Failed to close zip file system?", e);
            }
        }
    }

    public static NamespacedId getCurrentDimension() {
        WorldClient level = Minecraft.getMinecraft().world;

        if (level != null) {
            int dimId = level.provider.getDimension();
            if (dimId == 0) return DimensionId.OVERWORLD;
            if (dimId == -1) return DimensionId.NETHER;
            if (dimId == 1) return DimensionId.END;
            return new NamespacedId("minecraft", level.provider.getDimensionType().getName());
        } else {
            return lastDimension;
        }
    }

    private static WorldRenderingPipeline createPipeline(NamespacedId dimensionId) {
        if (currentPack == null) {
            // Completely disables shader-based rendering
            return new FixedFunctionWorldRenderingPipeline();
        }

        ProgramSet programs = currentPack.getProgramSet(dimensionId);

        try {
            return new DeferredWorldRenderingPipeline(programs);
        } catch (Exception e) {
            logger.error("Failed to create shader rendering pipeline, disabling shaders!", e);
            // TODO: This should be reverted if a dimension change causes shaders to compile again
            fallback = true;

            return new FixedFunctionWorldRenderingPipeline();
        }
    }

    @NotNull
    public static PipelineManager getPipelineManager() {
        if (pipelineManager == null) {
            pipelineManager = new PipelineManager(Iris::createPipeline);
        }

        return pipelineManager;
    }

    @NotNull
    public static Optional<ShaderPack> getCurrentPack() {
        return Optional.ofNullable(currentPack);
    }

    public static String getCurrentPackName() {
        return currentPackName;
    }

    public static IrisConfig getIrisConfig() {
        return irisConfig;
    }

    public static boolean isFallback() {
        return fallback;
    }

    public static String getVersion() {
        if (IRIS_VERSION == null) {
            return "Version info unknown!";
        }

        return IRIS_VERSION;
    }

    public static String getFormattedVersion() {
        TextFormatting color;
        String version = getVersion();

        if (version.endsWith("-development-environment")) {
            color = TextFormatting.GOLD;
            version = version.replace("-development-environment", " (Development Environment)");
        } else if (version.endsWith("-dirty") || version.contains("unknown") || version.endsWith("-nogit")) {
            color = TextFormatting.RED;
        } else if (version.contains("+rev.")) {
            color = TextFormatting.LIGHT_PURPLE;
        } else {
            color = TextFormatting.GREEN;
        }

        return color + version;
    }

    public static boolean isSodiumInstalled() {
        try {
            Class.forName("io.themade4.relictium.Relictium");
            return true;
        } catch (Throwable ignored) {
        }

        try {
            return Loader.isModLoaded("vintagium");
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static Path getShaderpacksDirectory() {
        if (shaderpacksDirectory == null) {
            shaderpacksDirectory = Launch.minecraftHome.toPath().resolve("shaderpacks");
        }

        return shaderpacksDirectory;
    }

    public static ShaderpackDirectoryManager getShaderpacksDirectoryManager() {
        if (shaderpacksDirectoryManager == null) {
            shaderpacksDirectoryManager = new ShaderpackDirectoryManager(getShaderpacksDirectory());
        }

        return shaderpacksDirectoryManager;
    }

    /**
     * Called very early on in Minecraft initialization. At this point we *cannot* safely access OpenGL, but we can do
     * some very basic setup, config loading, and environment checks.
     *
     * <p>This is roughly equivalent to Fabric Loader's ClientModInitializer#onInitializeClient entrypoint, except
     * it's entirely cross platform & we get to decide its exact semantics.</p>
     *
     * <p>This is called right before options are loaded, so we can add key bindings here.</p>
     */
    public void onEarlyInitialize() {
        try {
            if (!Files.exists(getShaderpacksDirectory())) {
                Files.createDirectories(getShaderpacksDirectory());
            }
        } catch (IOException e) {
            logger.warn("Failed to create the shaderpacks directory!");
            logger.warn("", e);
        }

        irisConfig = new IrisConfig(Minecraft.getMinecraft().gameDir.toPath().resolve("config").resolve(MODID + ".properties"));

        try {
            irisConfig.initialize();
        } catch (IOException e) {
            logger.error("Failed to initialize Oculus configuration, default values will be used instead");
            logger.error("", e);
        }

        reloadKeybind = new KeyBinding("iris.keybind.reload", Keyboard.KEY_R, "iris.keybinds");
        toggleShadersKeybind = new KeyBinding("iris.keybind.toggleShaders", Keyboard.KEY_K, "iris.keybinds");
        shaderpackScreenKeybind = new KeyBinding("iris.keybind.shaderPackSelection", Keyboard.KEY_O, "iris.keybinds");

        initialized = true;
    }

    @Mod.EventHandler
    public void onInitializeClient(final FMLPreInitializationEvent event) {
        if (!initialized) {
            new Iris().onEarlyInitialize();
        }
        IRIS_VERSION = Loader.instance().getModList().stream().filter(m -> m.getModId().equals(MODID)).findAny().map(ModContainer::getVersion).orElse("unknown");
        MinecraftForge.EVENT_BUS.register(this);
        ClientRegistry.registerKeyBinding(reloadKeybind);
        ClientRegistry.registerKeyBinding(toggleShadersKeybind);
        ClientRegistry.registerKeyBinding(shaderpackScreenKeybind);

        GLDebug.initRenderer();
        IrisRenderSystem.initRenderer();
        onRenderSystemInit();
    }

    @SubscribeEvent
    public void onKeyInput(InputEvent.KeyInputEvent event) {
        handleKeybinds(Minecraft.getMinecraft());
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START || pendingErrorScreen == null) {
            return;
        }

        GuiScreen screen = pendingErrorScreen;
        pendingErrorScreen = null;
        Minecraft.getMinecraft().displayGuiScreen(screen);
    }
}
