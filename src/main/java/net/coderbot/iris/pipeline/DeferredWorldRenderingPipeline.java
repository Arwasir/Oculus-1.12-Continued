package net.coderbot.iris.pipeline;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.google.common.primitives.Ints;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.client.renderer.GlStateManager;
import org.apache.commons.lang3.tuple.Pair;
import net.coderbot.iris.Iris;
import net.coderbot.iris.block_rendering.BlockMaterialMapping;
import net.coderbot.iris.block_rendering.BlockRenderingSettings;
import net.coderbot.iris.colorspace.ColorSpace;
import net.coderbot.iris.colorspace.ColorSpaceComputeConverter;
import net.coderbot.iris.colorspace.ColorSpaceConverter;
import net.coderbot.iris.colorspace.ColorSpaceFragmentConverter;
import net.coderbot.iris.features.FeatureFlags;
import net.coderbot.iris.gbuffer_overrides.matching.InputAvailability;
import net.coderbot.iris.gbuffer_overrides.matching.ProgramTable;
import net.coderbot.iris.gbuffer_overrides.matching.RenderCondition;
import net.coderbot.iris.gbuffer_overrides.matching.SpecialCondition;
import net.coderbot.iris.gbuffer_overrides.state.RenderTargetStateListener;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gl.blending.AlphaTestOverride;
import net.coderbot.iris.gl.blending.BlendModeOverride;
import net.coderbot.iris.gl.blending.BufferBlendOverride;
import net.coderbot.iris.gl.framebuffer.GlFramebuffer;
import net.coderbot.iris.gl.image.GlImage;
import net.coderbot.iris.gl.image.ImageClearPass;
import net.coderbot.iris.gl.image.ImageInformation;
import net.coderbot.iris.gl.program.*;
import net.coderbot.iris.gl.texture.DepthBufferFormat;
import net.coderbot.iris.gui.option.IrisVideoSettings;
import net.coderbot.iris.layer.GbufferPrograms;
import net.coderbot.iris.mixin.GlStateManagerAccessor;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.coderbot.iris.pipeline.transform.PatchShaderType;
import net.coderbot.iris.pipeline.transform.TransformPatcher;
import net.coderbot.iris.postprocess.BufferFlipper;
import net.coderbot.iris.postprocess.CenterDepthSampler;
import net.coderbot.iris.postprocess.CompositeRenderer;
import net.coderbot.iris.postprocess.FinalPassRenderer;
import net.coderbot.iris.rendertarget.NativeImageBackedSingleColorTexture;
import net.coderbot.iris.rendertarget.RenderTargets;
import net.coderbot.iris.samplers.IrisImages;
import net.coderbot.iris.samplers.IrisSamplers;
import net.coderbot.iris.shaderpack.*;
import net.coderbot.iris.shaderpack.loading.ProgramId;
import net.coderbot.iris.shaderpack.texture.TextureStage;
import net.coderbot.iris.shadows.ShadowCompositeRenderer;
import net.coderbot.iris.shadows.ShadowRenderTargets;
import net.coderbot.iris.texture.TextureInfoCache;
import net.coderbot.iris.texture.format.TextureFormat;
import net.coderbot.iris.texture.format.TextureFormatLoader;
import net.coderbot.iris.texture.pbr.PBRTextureHolder;
import net.coderbot.iris.texture.pbr.PBRTextureManager;
import net.coderbot.iris.texture.pbr.PBRType;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.coderbot.iris.uniforms.CommonUniforms;
import net.coderbot.iris.uniforms.FrameUpdateNotifier;
import net.coderbot.iris.uniforms.custom.CustomUniforms;
import net.coderbot.iris.vendored.joml.Vector3d;
import net.coderbot.iris.vendored.joml.Vector4f;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import me.jellysquid.mods.sodium.client.gl.device.RenderDevice;
import me.jellysquid.mods.sodium.client.gl.shader.IShaderPipeline;
import me.jellysquid.mods.sodium.client.gl.shader.ShaderPipelineManager;
import me.jellysquid.mods.sodium.client.model.vertex.type.ChunkVertexType;
import me.jellysquid.mods.sodium.client.render.chunk.passes.BlockRenderPass;
import net.coderbot.iris.compat.sodium.impl.vertex_format.IrisModelVertexFormats;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.*;
import java.util.function.IntFunction;
import java.util.function.Supplier;

/**
 * Encapsulates the compiled shader program objects for the currently loaded shaderpack.
 */
public class DeferredWorldRenderingPipeline implements WorldRenderingPipeline, RenderTargetStateListener, IShaderPipeline {
    private final RenderTargets renderTargets;
    private final Supplier<ShadowRenderTargets> shadowTargetsSupplier;
    private final ProgramTable<Pass> table;
    private final CompositeRenderer prepareRenderer;
    @Nullable
    private final ShadowRenderer shadowRenderer;
    @Nullable
    private final ShadowCompositeRenderer shadowCompositeRenderer;
    private final int shadowMapResolution;
    private final CompositeRenderer deferredRenderer;
    private final CompositeRenderer compositeRenderer;
    private final FinalPassRenderer finalPassRenderer;
    /**
     * Set by {@link #beginHand()} and consumed by {@link #finalizeLevelRendering()}: when the hand
     * actually rendered this frame, {@code depthtex1} must be refreshed after it.
     */
    private boolean handDepthAvailable;

    private final CustomTextureManager customTextureManager;
    private final AbstractTexture whitePixel;
    private final Set<GlImage> customImages;
    private final ImmutableList<ImageClearPass> clearImages;
    private final FrameUpdateNotifier updateNotifier;
    /**
     * The custom uniform expression engine for this pack. Built from the pack's
     * {@code uniform.<type>.<name>} / {@code variable.<type>.<name>} declarations plus the fixed
     * inputs registered through {@link CommonUniforms#addNonDynamicUniforms}.
     */
    private final CustomUniforms customUniforms;
    private final CenterDepthSampler centerDepthSampler;
    private final ImmutableSet<Integer> flippedBeforeShadow;
    private final ImmutableSet<Integer> flippedAfterPrepare;
    private final ImmutableSet<Integer> flippedAfterTranslucent;
    private final SodiumTerrainPipeline sodiumTerrainPipeline;
    private final ColorSpaceConverter colorSpaceConverter;
    private final HorizonRenderer horizonRenderer = new HorizonRenderer();
    private final float sunPathRotation;
    private final CloudSetting cloudSetting;
    private final boolean shouldRenderUnderwaterOverlay;
    private final boolean shouldRenderVignette;
    private final boolean shouldRenderSun;
    private final boolean shouldRenderMoon;
    private final boolean shouldWriteRainAndSnowToDepthBuffer;
    private final ParticleRenderingSettings particleRenderingSettings;
    private final boolean shouldRenderPrepareBeforeShadow;
    private final boolean oldLighting;
    private final boolean allowConcurrentCompute;
    private final OptionalInt forcedShadowRenderDistanceChunks;
    boolean sodiumTerrainRendering = false;
    @Nullable
    private ShadowRenderTargets shadowRenderTargets;
    @Nullable
    private final ComputeProgram[] shadowComputes;
    private ImmutableList<ClearPass> clearPassesFull;
    private ImmutableList<ClearPass> clearPasses;
    private final ImmutableList<ClearPass> shadowClearPasses;
    private final ImmutableList<ClearPass> shadowClearPassesFull;
    private Pass current = null;
    private WorldRenderingPhase overridePhase = null;
    private WorldRenderingPhase phase = WorldRenderingPhase.NONE;
    private boolean isBeforeTranslucent;
    private boolean isRenderingShadow = false;
    private InputAvailability inputs = new InputAvailability(false, false, false);
    private SpecialCondition special = null;
    private boolean shouldBindPBR;
    private int currentNormalTexture;
    // TEMPORARY counter for the [PBRBIND] probe (2026-09-27). Remove with it.
    private static int pbrProbeCount = 0;
    // TEMPORARY probe limiter for [ENTPROBE] (one line per 5 s, global by design: per-program
    // limiters were already proven to spam with alternating handles). Remove with the probe.
    private static long iris$lastEntityPassProbe = 0L;
    private int currentSpecularTexture;
    private final PackDirectives packDirectives;
    private ColorSpace currentColorSpace;
    private boolean isPostChain;
    private boolean isMainBound = true;
    // TODO: better way to avoid this global state?
    private boolean isRenderingWorld = false;
    private boolean isRenderingFullScreenPass = false;

    public DeferredWorldRenderingPipeline(ProgramSet programs) {
        Objects.requireNonNull(programs);

        this.cloudSetting = programs.getPackDirectives().getCloudSetting();
        this.shouldRenderUnderwaterOverlay = programs.getPackDirectives().underwaterOverlay();
        this.shouldRenderVignette = programs.getPackDirectives().vignette();
        this.shouldRenderSun = programs.getPackDirectives().shouldRenderSun();
        this.shouldRenderMoon = programs.getPackDirectives().shouldRenderMoon();
        this.shouldWriteRainAndSnowToDepthBuffer = programs.getPackDirectives().rainDepth();
        if (programs.getPackDirectives().getParticleRenderingSettings() != ParticleRenderingSettings.UNSET) {
            this.particleRenderingSettings = programs.getPackDirectives().getParticleRenderingSettings();
        } else if (hasDeferredPrograms(programs)) {
            // Modern Iris: deferred programs present && !separateEntityDraws -> AFTER, else MIXED.
            // The 1.12.2 port has no separateEntityDraws directive, so it is treated as false.
            this.particleRenderingSettings = ParticleRenderingSettings.AFTER;
        } else {
            this.particleRenderingSettings = ParticleRenderingSettings.MIXED;
        }
        this.allowConcurrentCompute = programs.getPackDirectives().getConcurrentCompute();
        this.shouldRenderPrepareBeforeShadow = programs.getPackDirectives().isPrepareBeforeShadow();
        this.oldLighting = programs.getPackDirectives().isOldLighting();
        this.updateNotifier = new FrameUpdateNotifier();

        this.packDirectives = programs.getPackDirectives();

        this.customUniforms = programs.getPack().customUniforms.build(
                holder -> CommonUniforms.addNonDynamicUniforms(holder, programs.getPack().getIdMap(),
                        programs.getPackDirectives(), this.updateNotifier));

        Framebuffer mainTarget = Minecraft.getMinecraft().getFramebuffer();

        this.customImages = new LinkedHashSet<>();
        ImmutableList.Builder<ImageClearPass> clearImagesBuilder = ImmutableList.builder();
        // The CUSTOM_IMAGES feature flag is added centrally after review. Until it is available
        // (and on hardware that cannot support it), keep images inactive so packs that already ran
        // without the flag keep their current fallback path and do not allocate unused volumes.
        if (!FeatureFlags.isInvalid("CUSTOM_IMAGES")) {
            for (ImageInformation information : programs.getPack().getIrisCustomImages()) {
                GlImage image;
                if (information.isRelative()) {
                    image = new GlImage.Relative(information.name(), information.samplerName(), information.format(),
                            information.internalTextureFormat(), information.type(), information.clear(),
                            information.relativeWidth(), information.relativeHeight(),
                            mainTarget.framebufferWidth, mainTarget.framebufferHeight);
                } else {
                    image = new GlImage(information.name(), information.samplerName(), information.target(),
                            information.format(), information.internalTextureFormat(), information.type(),
                            information.clear(), information.width(), information.height(), information.depth());
                }
                customImages.add(image);
                if (image.shouldClear()) {
                    clearImagesBuilder.add(ImageClearPass.create(image));
                }
            }
        }
        this.clearImages = clearImagesBuilder.build();

        // NB: In 1.12.2, Minecraft's depth buffer is a renderbuffer, not a texture. It cannot be
        // attached to our framebuffers or sampled by shaders, so we own our own depth texture
        // (see RenderTargets.mainDepth) and use the default depth format.
        DepthBufferFormat depthBufferFormat = DepthBufferFormat.DEPTH;

        this.renderTargets = new RenderTargets(mainTarget.framebufferWidth, mainTarget.framebufferHeight,
                depthBufferFormat, programs.getPackDirectives().getRenderTargetDirectives().getRenderTargetSettings(), programs.getPackDirectives());

        this.sunPathRotation = programs.getPackDirectives().getSunPathRotation();
        Iris.logger.info("[SUNPATH] pack={} sunPathRotation={}",
                Iris.getCurrentPackName(), this.sunPathRotation);

        PackShadowDirectives shadowDirectives = programs.getPackDirectives().getShadowDirectives();

        if (shadowDirectives.isDistanceRenderMulExplicit()) {
            if (shadowDirectives.getDistanceRenderMul() >= 0.0) {
                // add 15 and then divide by 16 to ensure we're rounding up
                forcedShadowRenderDistanceChunks =
                        OptionalInt.of(((int) (shadowDirectives.getDistance() * shadowDirectives.getDistanceRenderMul()) + 15) / 16);
            } else {
                forcedShadowRenderDistanceChunks = OptionalInt.of(-1);
            }
        } else {
            forcedShadowRenderDistanceChunks = OptionalInt.empty();
        }

        BlockRenderingSettings.INSTANCE.setBlockStateIds(
                BlockMaterialMapping.createBlockStateIdMap(programs.getPack().getIdMap().getBlockProperties()));
        BlockRenderingSettings.INSTANCE.setBlockTypeIds(BlockMaterialMapping.createBlockTypeMap(programs.getPack().getIdMap().getBlockRenderTypeMap()));

        BlockRenderingSettings.INSTANCE.setEntityIds(programs.getPack().getIdMap().getEntityIdMap());
        BlockRenderingSettings.INSTANCE.setAmbientOcclusionLevel(programs.getPackDirectives().getAmbientOcclusionLevel());
        BlockRenderingSettings.INSTANCE.setDisableDirectionalShading(shouldDisableDirectionalShading());
        BlockRenderingSettings.INSTANCE.setUseSeparateAo(programs.getPackDirectives().shouldUseSeparateAo());
        BlockRenderingSettings.INSTANCE.setUseExtendedVertexFormat(true);

        // Don't clobber anything in texture unit 0. It probably won't cause issues, but we're just being cautious here.
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE2);

        customTextureManager = new CustomTextureManager(programs.getPackDirectives(), programs.getPack().getCustomTextureDataMap(), programs.getPack().getCustomNoiseTexture());

        whitePixel = new NativeImageBackedSingleColorTexture(255, 255, 255, 255);

        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);

        this.flippedBeforeShadow = ImmutableSet.of();

        BufferFlipper flipper = new BufferFlipper();

        this.centerDepthSampler = new CenterDepthSampler(() -> getRenderTargets().getDepthTexture(), programs.getPackDirectives().getCenterDepthHalfLife());

        this.shadowMapResolution = programs.getPackDirectives().getShadowDirectives().getResolution();

        this.shadowTargetsSupplier = () -> {
            if (shadowRenderTargets == null) {
                this.shadowRenderTargets = new ShadowRenderTargets(shadowMapResolution, shadowDirectives);
            }

            return shadowRenderTargets;
        };

        PatchedShaderPrinter.resetPrintState();

        this.prepareRenderer = new CompositeRenderer(programs.getPackDirectives(), programs.getPrepare(), programs.getPrepareCompute(), renderTargets,
                customTextureManager.getNoiseTexture(), updateNotifier, centerDepthSampler, flipper, shadowTargetsSupplier,
                customTextureManager.getCustomTextureIdMap(TextureStage.PREPARE), customImages,
                programs.getPackDirectives().getExplicitFlips("prepare_pre"), customUniforms);

        flippedAfterPrepare = flipper.snapshot();

        this.deferredRenderer = new CompositeRenderer(programs.getPackDirectives(), programs.getDeferred(), programs.getDeferredCompute(), renderTargets,
                customTextureManager.getNoiseTexture(), updateNotifier, centerDepthSampler, flipper, shadowTargetsSupplier,
                customTextureManager.getCustomTextureIdMap(TextureStage.DEFERRED), customImages,
                programs.getPackDirectives().getExplicitFlips("deferred_pre"), customUniforms);

        flippedAfterTranslucent = flipper.snapshot();

        this.compositeRenderer = new CompositeRenderer(programs.getPackDirectives(), programs.getComposite(), programs.getCompositeCompute(), renderTargets,
                customTextureManager.getNoiseTexture(), updateNotifier, centerDepthSampler, flipper, shadowTargetsSupplier,
                customTextureManager.getCustomTextureIdMap(TextureStage.COMPOSITE_AND_FINAL), customImages,
                programs.getPackDirectives().getExplicitFlips("composite_pre"), customUniforms);
        this.finalPassRenderer = new FinalPassRenderer(programs, renderTargets, customTextureManager.getNoiseTexture(), updateNotifier, flipper.snapshot(),
                centerDepthSampler, shadowTargetsSupplier,
                customTextureManager.getCustomTextureIdMap(TextureStage.COMPOSITE_AND_FINAL), customImages,
                this.compositeRenderer.getFlippedAtLeastOnceFinal(), customUniforms);

        // [(textured=false,lightmap=false), (textured=true,lightmap=false), (textured=true,lightmap=true)]
        ProgramId[] ids = new ProgramId[]{
                ProgramId.Basic, ProgramId.Textured, ProgramId.TexturedLit,
                ProgramId.SkyBasic, ProgramId.SkyTextured, ProgramId.SkyTextured,
                null, null, ProgramId.Terrain,
                null, null, ProgramId.Water,
                null, ProgramId.Clouds, ProgramId.Clouds,
                null, ProgramId.DamagedBlock, ProgramId.DamagedBlock,
                ProgramId.Block, ProgramId.Block, ProgramId.Block,
                ProgramId.BeaconBeam, ProgramId.BeaconBeam, ProgramId.BeaconBeam,
                ProgramId.Entities, ProgramId.Entities, ProgramId.Entities,
                ProgramId.EntitiesTrans, ProgramId.EntitiesTrans, ProgramId.EntitiesTrans,
                null, ProgramId.ArmorGlint, ProgramId.ArmorGlint,
                null, ProgramId.SpiderEyes, ProgramId.SpiderEyes,
                ProgramId.Hand, ProgramId.Hand, ProgramId.Hand,
                ProgramId.HandWater, ProgramId.HandWater, ProgramId.HandWater,
                null, null, ProgramId.Weather,
                // world border uses textured_lit even though it has no lightmap :/
                null, ProgramId.TexturedLit, ProgramId.TexturedLit,
                ProgramId.Shadow, ProgramId.Shadow, ProgramId.Shadow
        };

        if (ids.length != RenderCondition.values().length * 3) {
            throw new IllegalStateException("Program ID table length mismatch");
        }

        ProgramFallbackResolver resolver = new ProgramFallbackResolver(programs);

        Map<Pair<ProgramId, InputAvailability>, Pass> cachedPasses = new HashMap<>();

        this.shadowComputes = createShadowComputes(programs.getShadowCompute(), programs);

        this.table = new ProgramTable<>((condition, availability) -> {
            int idx;

            if (availability.texture && availability.lightmap) {
                idx = 2;
            } else if (availability.texture) {
                idx = 1;
            } else {
                idx = 0;
            }

            ProgramId id = ids[condition.ordinal() * 3 + idx];

            if (id == null) {
                id = ids[idx];
            }

            ProgramId finalId = id;

            return cachedPasses.computeIfAbsent(Pair.of(id, availability), p -> {
                ProgramSource source = resolver.resolveNullable(p.getLeft());

                if (condition == RenderCondition.SHADOW) {
                    if (!shadowDirectives.isShadowEnabled().orElse(shadowRenderTargets != null)) {
                        // shadow is not used
                        return null;
                    } else if (source == null) {
                        // still need the custom framebuffer, viewport, and blend mode behavior
                        GlFramebuffer shadowFb =
                                shadowTargetsSupplier.get().createShadowFramebuffer(shadowRenderTargets.snapshot(), new int[]{0});
                        return new Pass(null, shadowFb, shadowFb, null,
                                BlendModeOverride.OFF, Collections.emptyList(), true);
                    }
                }

                if (source == null) {
                    return createDefaultPass();
                }

                try {
                    return createPass(source, availability, condition == RenderCondition.SHADOW, finalId);
                } catch (Exception e) {
                    throw new RuntimeException("Failed to create pass for " + source.getName() + " for rendering condition "
                            + condition + " specialized to input availability " + availability, e);
                }
            });
        });

        if (shadowRenderTargets == null && shadowDirectives.isShadowEnabled() == OptionalBoolean.TRUE) {
            shadowRenderTargets = new ShadowRenderTargets(shadowMapResolution, shadowDirectives);
        }

        if (shadowRenderTargets != null) {
            this.shadowClearPasses = ClearPassCreator.createShadowClearPasses(shadowRenderTargets, false, shadowDirectives);
            this.shadowClearPassesFull = ClearPassCreator.createShadowClearPasses(shadowRenderTargets, true, shadowDirectives);

            if (programs.getPackDirectives().getShadowDirectives().isShadowEnabled().orElse(true)) {
                this.shadowCompositeRenderer = new ShadowCompositeRenderer(programs.getPackDirectives(),
                        programs.getShadowComposite(), programs.getShadowCompCompute(), shadowRenderTargets,
                        customTextureManager.getNoiseTexture(), updateNotifier,
                        customTextureManager.getCustomTextureIdMap(TextureStage.SHADOWCOMP), customImages,
                        programs.getPackDirectives().getExplicitFlips("shadowcomp_pre"), customUniforms);

                this.shadowRenderer = new ShadowRenderer(programs.getShadow().orElse(null),
                        programs.getPackDirectives(), shadowRenderTargets, shadowCompositeRenderer);
                Program shadowProgram = table.match(RenderCondition.SHADOW, new InputAvailability(true, true, true)).getProgram();
                shadowRenderer.setUsesImages(shadowProgram != null && shadowProgram.getActiveImages() > 0);
            } else {
                this.shadowCompositeRenderer = null;
                shadowRenderer = null;
            }
        } else {
            this.shadowClearPasses = ImmutableList.of();
            this.shadowClearPassesFull = ImmutableList.of();
            this.shadowCompositeRenderer = null;
            this.shadowRenderer = null;
        }

        this.clearPassesFull = ClearPassCreator.createClearPasses(renderTargets, true,
                programs.getPackDirectives().getRenderTargetDirectives());
        this.clearPasses = ClearPassCreator.createClearPasses(renderTargets, false,
                programs.getPackDirectives().getRenderTargetDirectives());

        // SodiumTerrainPipeline setup follows.

        Supplier<ImmutableSet<Integer>> flipped =
                () -> isBeforeTranslucent ? flippedAfterPrepare : flippedAfterTranslucent;

        IntFunction<ProgramSamplers> createTerrainSamplers = (programId) -> {
            ProgramSamplers.Builder builder = ProgramSamplers.builder(programId, IrisSamplers.WORLD_RESERVED_TEXTURE_UNITS);
            ProgramSamplers.CustomTextureSamplerInterceptor customTextureSamplerInterceptor = ProgramSamplers.customTextureSamplerInterceptor(builder, customTextureManager.getCustomTextureIdMap(TextureStage.GBUFFERS_AND_SHADOW));

            IrisSamplers.addRenderTargetSamplers(customTextureSamplerInterceptor, flipped, renderTargets, false);
            IrisSamplers.addLevelSamplers(customTextureSamplerInterceptor, this, whitePixel, new InputAvailability(true, true, false));
            IrisSamplers.addWorldDepthSamplers(customTextureSamplerInterceptor, renderTargets);
            IrisSamplers.addNoiseSampler(customTextureSamplerInterceptor, customTextureManager.getNoiseTexture());
            IrisImages.addCustomSamplers(customTextureSamplerInterceptor, customImages);

            if (IrisSamplers.hasShadowSamplers(customTextureSamplerInterceptor)) {
                IrisSamplers.addShadowSamplers(customTextureSamplerInterceptor, Objects.requireNonNull(shadowRenderTargets));
            }

            return builder.build();
        };

        IntFunction<ProgramImages> createTerrainImages = (programId) -> {
            ProgramImages.Builder builder = ProgramImages.builder(programId);

            IrisImages.addRenderTargetImages(builder, flipped, renderTargets);
            IrisImages.addCustomImages(builder, customImages);

            if (IrisImages.hasShadowImages(builder)) {
                IrisImages.addShadowColorImages(builder, Objects.requireNonNull(shadowRenderTargets));
            }

            return builder.build();
        };

        IntFunction<ProgramSamplers> createShadowTerrainSamplers = (programId) -> {
            ProgramSamplers.Builder builder = ProgramSamplers.builder(programId, IrisSamplers.WORLD_RESERVED_TEXTURE_UNITS);
            ProgramSamplers.CustomTextureSamplerInterceptor customTextureSamplerInterceptor = ProgramSamplers.customTextureSamplerInterceptor(builder, customTextureManager.getCustomTextureIdMap(TextureStage.GBUFFERS_AND_SHADOW));

            IrisSamplers.addRenderTargetSamplers(customTextureSamplerInterceptor, () -> flippedAfterPrepare, renderTargets, false);
            IrisSamplers.addLevelSamplers(customTextureSamplerInterceptor, this, whitePixel, new InputAvailability(true, true, false));
            IrisSamplers.addNoiseSampler(customTextureSamplerInterceptor, customTextureManager.getNoiseTexture());
            IrisImages.addCustomSamplers(customTextureSamplerInterceptor, customImages);

            // Only initialize these samplers if the shadow map renderer exists.
            // Otherwise, this program shouldn't be used at all?
            if (IrisSamplers.hasShadowSamplers(customTextureSamplerInterceptor)) {
                IrisSamplers.addShadowSamplers(customTextureSamplerInterceptor, Objects.requireNonNull(shadowRenderTargets));
            }

            return builder.build();
        };

        IntFunction<ProgramImages> createShadowTerrainImages = (programId) -> {
            ProgramImages.Builder builder = ProgramImages.builder(programId);

            IrisImages.addRenderTargetImages(builder, () -> flippedAfterPrepare, renderTargets);
            IrisImages.addCustomImages(builder, customImages);

            if (IrisImages.hasShadowImages(builder)) {
                IrisImages.addShadowColorImages(builder, Objects.requireNonNull(shadowRenderTargets));
            }

            return builder.build();
        };

        this.sodiumTerrainPipeline = new SodiumTerrainPipeline(this, programs, createTerrainSamplers,
                shadowRenderer == null ? null : createShadowTerrainSamplers, createTerrainImages,
                shadowRenderer == null ? null : createShadowTerrainImages, customUniforms);

        if (programs.getPackDirectives().supportsColorCorrection()) {
            colorSpaceConverter = new ColorSpaceConverter() {
                @Override
                public void rebuildProgram(int width, int height, ColorSpace colorSpace) {

                }

                @Override
                public void process(int target) {

                }
            };
        } else {
            if (IrisRenderSystem.supportsCompute()) {
                colorSpaceConverter = new ColorSpaceComputeConverter(mainTarget.framebufferWidth, mainTarget.framebufferHeight, IrisVideoSettings.colorSpace);
            } else {
                colorSpaceConverter = new ColorSpaceFragmentConverter(mainTarget.framebufferWidth, mainTarget.framebufferHeight, IrisVideoSettings.colorSpace);
            }
        }

        currentColorSpace = IrisVideoSettings.colorSpace;

        // All world passes have been built by the ProgramTable above, so every program's custom
        // uniform locations are now known. Drop uniforms that ended up unused by any of them.
        customUniforms.optimise();
    }

    private static boolean hasDeferredPrograms(ProgramSet programs) {
        // ProgramSet.readProgramArray always returns a fixed-size array filled with ProgramSource
        // objects, so "deferred programs present" has to be tested by source validity, not length.
        for (ProgramSource source : programs.getDeferred()) {
            if (source != null && source.isValid()) {
                return true;
            }
        }

        return false;
    }

    private static void destroyPasses(ProgramTable<Pass> table) {
        Set<Pass> destroyed = new HashSet<>();

        table.forEach(pass -> {
            if (pass == null) {
                return;
            }

            if (destroyed.contains(pass)) {
                return;
            }

            pass.destroy();
            destroyed.add(pass);
        });
    }

    private RenderTargets getRenderTargets() {
        return renderTargets;
    }

    private void checkWorld() {
        // If we're not in a world, then obviously we cannot possibly be rendering a world.
        if (Minecraft.getMinecraft().world == null) {
            isRenderingWorld = false;
            current = null;
        }
    }

    @Override
    public boolean shouldDisableVanillaEntityShadows() {
        // OptiFine seems to disable vanilla shadows when the shaderpack uses shadow mapping?
        return shadowRenderer != null;
    }

    @Override
    public boolean shouldDisableDirectionalShading() {
        return !oldLighting;
    }

    @Override
    public CloudSetting getCloudSetting() {
        return cloudSetting;
    }

    @Override
    public boolean shouldRenderUnderwaterOverlay() {
        return shouldRenderUnderwaterOverlay;
    }

    @Override
    public boolean shouldRenderVignette() {
        return shouldRenderVignette;
    }

    @Override
    public boolean shouldRenderSun() {
        return shouldRenderSun;
    }

    @Override
    public boolean shouldRenderMoon() {
        return shouldRenderMoon;
    }

    @Override
    public boolean shouldWriteRainAndSnowToDepthBuffer() {
        return shouldWriteRainAndSnowToDepthBuffer;
    }

    @Override
    public ParticleRenderingSettings getParticleRenderingSettings() {
        return particleRenderingSettings;
    }

    @Override
    public boolean allowConcurrentCompute() {
        return allowConcurrentCompute;
    }

    @Override
    public float getSunPathRotation() {
        return sunPathRotation;
    }

    private RenderCondition getCondition(WorldRenderingPhase phase) {
        if (isRenderingShadow) {
            return RenderCondition.SHADOW;
        }

        if (special != null) {
            if (special == SpecialCondition.BEACON_BEAM) {
                return RenderCondition.BEACON_BEAM;
            } else if (special == SpecialCondition.ENTITY_EYES) {
                return RenderCondition.ENTITY_EYES;
            } else if (special == SpecialCondition.GLINT) {
                return RenderCondition.GLINT;
            }
        }

        switch (phase) {
            case NONE:
            case OUTLINE:
            case DEBUG:
            case PARTICLES:
                return RenderCondition.DEFAULT;
            case SKY:
            case SUNSET:
            case CUSTOM_SKY:
            case SUN:
            case MOON:
            case STARS:
            case VOID:
                return RenderCondition.SKY;
            case TERRAIN_SOLID:
            case TERRAIN_CUTOUT:
            case TERRAIN_CUTOUT_MIPPED:
                return RenderCondition.TERRAIN_OPAQUE;
            case ENTITIES:
                if (GlStateManagerAccessor.getBLEND().srcFactor == GlStateManager.SourceFactor.SRC_ALPHA.factor && GlStateManagerAccessor.getBLEND().dstFactor == GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA.factor && GlStateManagerAccessor.getBLEND().srcFactorAlpha == GlStateManager.SourceFactor.ONE.factor && GlStateManagerAccessor.getBLEND().dstFactorAlpha == GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA.factor) {
                    return RenderCondition.ENTITIES_TRANSLUCENT;
                } else {
                    return RenderCondition.ENTITIES;
                }
            case BLOCK_ENTITIES:
                return RenderCondition.BLOCK_ENTITIES;
            case DESTROY:
                return RenderCondition.DESTROY;
            case HAND_SOLID:
                return RenderCondition.HAND_OPAQUE;
            case TERRAIN_TRANSLUCENT:
            case TRIPWIRE:
                return RenderCondition.TERRAIN_TRANSLUCENT;
            case CLOUDS:
                return RenderCondition.CLOUDS;
            case RAIN_SNOW:
                return RenderCondition.RAIN_SNOW;
            case HAND_TRANSLUCENT:
                return RenderCondition.HAND_TRANSLUCENT;
            case WORLD_BORDER:
                return RenderCondition.WORLD_BORDER;
            default:
                throw new IllegalStateException("Unknown render phase " + phase);
        }
    }

    private void matchPass() {
        if (!isRenderingWorld || isRenderingFullScreenPass || isPostChain || !isMainBound) {
            return;
        }

        if (sodiumTerrainRendering) {
            beginPass(table.match(getCondition(getPhase()), new InputAvailability(true, true, false)));
            return;
        }

        InputAvailability effective = getEffectiveInputs();
        Pass matched = table.match(getCondition(getPhase()), effective);

        // TEMPORARY probe (remove after validation): proves which InputAvailability the
        // entity/block-entity/hand draw actually uses and which program handle it selected.
        // A global 5 s limiter is deliberate; per-program limiters spam when handles alternate.
        long probeNow = System.currentTimeMillis();
        if (probeNow - iris$lastEntityPassProbe >= 5000L && isEntityLikePhase(getPhase())) {
            iris$lastEntityPassProbe = probeNow;
            Iris.logger.info("[ENTPROBE] phase={} condition={} inputs={} effective={} program={} pass={}",
                    getPhase(), getCondition(getPhase()), inputs, effective,
                    matched.program == null ? "null" : matched.program.getProgramId(), matched.debugName);
        }

        beginPass(matched);
    }

    /**
     * 1.12.2 port: the vanilla renderer guarantees the lightmap input for these phases.
     * {@code EntityRenderer.enableLightmap()} binds the lightmap texture and installs the unit-1
     * texture matrix, and {@code RenderManager.renderEntityStatic} sets the unit-1 lightmap
     * coordinate before every entity; block entities and TE draws happen inside the same
     * enableLightmap span, and the first-person hand uses the lightmap as well. The sticky
     * {@link net.coderbot.iris.gbuffer_overrides.state.StateTracker} can still be false on the
     * first frames after load/reload, which selected the no-lightmap shader variant: that variant
     * replaces the coordinate with the constant (240,240) and makes every mob fullbright.
     * Force the input only where vanilla guarantees it, and never for the shadow pass (the shadow
     * program is compiled for its own availability).
     */
    private InputAvailability getEffectiveInputs() {
        if (isRenderingShadow || inputs.lightmap) {
            return inputs;
        }

        switch (getPhase()) {
            case ENTITIES:
            case BLOCK_ENTITIES:
            case HAND_SOLID:
            case HAND_TRANSLUCENT:
                return new InputAvailability(inputs.texture, true, inputs.overlay);
            default:
                return inputs;
        }
    }

    private static boolean isEntityLikePhase(WorldRenderingPhase phase) {
        return phase == WorldRenderingPhase.ENTITIES
                || phase == WorldRenderingPhase.BLOCK_ENTITIES
                || phase == WorldRenderingPhase.HAND_SOLID
                || phase == WorldRenderingPhase.HAND_TRANSLUCENT;
    }

    public void beginPass(Pass pass) {
        if (current == pass) {
            return;
        }

        if (current != null) {
            current.stopUsing();
        }

        current = pass;

        if (pass != null) {
            pass.use();
        } else {
            Program.unbind();
        }
    }

    private Pass createDefaultPass() {
        GlFramebuffer framebufferBeforeTranslucents;
        GlFramebuffer framebufferAfterTranslucents;

        framebufferBeforeTranslucents =
                renderTargets.createGbufferFramebuffer(flippedAfterPrepare, new int[]{0});
        framebufferAfterTranslucents =
                renderTargets.createGbufferFramebuffer(flippedAfterTranslucent, new int[]{0});

        Pass pass = new Pass(null, framebufferBeforeTranslucents, framebufferAfterTranslucents, null,
                null, Collections.emptyList(), false);
        // TEMPORARY PROBE 2026-11-09
        pass.debugName = "default(no program)";
        return pass;
    }

    private Pass createPass(ProgramSource source, InputAvailability availability, boolean shadow, ProgramId id) {
        // TODO: Properly handle empty shaders?
        Map<PatchShaderType, String> transformed = TransformPatcher.patchAttributes(
                source.getVertexSource().orElseThrow(NullPointerException::new),
                source.getGeometrySource().orElse(null),
                source.getFragmentSource().orElseThrow(NullPointerException::new),
                availability);
        String vertex = transformed.get(PatchShaderType.VERTEX);
        String geometry = transformed.get(PatchShaderType.GEOMETRY);
        String fragment = transformed.get(PatchShaderType.FRAGMENT);

        PatchedShaderPrinter.debugPatchedShaders(source.getName(), vertex, geometry, fragment);

        ProgramBuilder builder = ProgramBuilder.begin(source.getName(), vertex, geometry, fragment,
                IrisSamplers.WORLD_RESERVED_TEXTURE_UNITS);

        // TEMPORARY PROBE 2026-11-09: records which source file a condition actually resolved to,
        // so [ENTPROBE] can say whether HAND_SOLID ran gbuffers_hand or a fallback.
        Pass pass = createPassInner(builder, source.getParent().getPack().getIdMap(), source.getDirectives(), source.getParent().getPackDirectives(), availability, shadow, id);
        pass.debugName = id + "<-" + source.getName();
        return pass;
    }

    private Pass createPassInner(ProgramBuilder builder, IdMap map, ProgramDirectives programDirectives,
                                 PackDirectives packDirectives, InputAvailability availability, boolean shadow, ProgramId id) {

        CommonUniforms.addCommonUniforms(builder, map, packDirectives, updateNotifier);

        Supplier<ImmutableSet<Integer>> flipped;

        if (shadow) {
            flipped = () -> (shouldRenderPrepareBeforeShadow ? flippedAfterPrepare : flippedBeforeShadow);
        } else {
            flipped = () -> isBeforeTranslucent ? flippedAfterPrepare : flippedAfterTranslucent;
        }

        TextureStage textureStage = TextureStage.GBUFFERS_AND_SHADOW;

        ProgramSamplers.CustomTextureSamplerInterceptor customTextureSamplerInterceptor =
                ProgramSamplers.customTextureSamplerInterceptor(builder,
                        customTextureManager.getCustomTextureIdMap(textureStage));

        IrisSamplers.addRenderTargetSamplers(customTextureSamplerInterceptor, flipped, renderTargets, false);
        IrisImages.addRenderTargetImages(builder, flipped, renderTargets);
        IrisImages.addCustomSamplers(customTextureSamplerInterceptor, customImages);
        IrisImages.addCustomImages(builder, customImages);

        if (!shouldBindPBR) {
            shouldBindPBR = IrisSamplers.hasPBRSamplers(customTextureSamplerInterceptor);
        }

        IrisSamplers.addLevelSamplers(customTextureSamplerInterceptor, this, whitePixel, availability);

        if (!shadow) {
            IrisSamplers.addWorldDepthSamplers(customTextureSamplerInterceptor, renderTargets);
        }

        IrisSamplers.addNoiseSampler(customTextureSamplerInterceptor, customTextureManager.getNoiseTexture());

        if (IrisSamplers.hasShadowSamplers(customTextureSamplerInterceptor)) {
            if (!shadow) {
                shadowTargetsSupplier.get();
            }

            if (shadowRenderTargets != null) {
                IrisSamplers.addShadowSamplers(customTextureSamplerInterceptor, shadowRenderTargets);
                IrisImages.addShadowColorImages(builder, shadowRenderTargets);
            }
        }

        GlFramebuffer framebufferBeforeTranslucents;
        GlFramebuffer framebufferAfterTranslucents;

        if (shadow) {
            // Always add both draw buffers on the shadow pass.
            framebufferBeforeTranslucents =
                    shadowTargetsSupplier.get().createShadowFramebuffer(shadowRenderTargets.snapshot(), new int[]{0, 1});
            framebufferAfterTranslucents = framebufferBeforeTranslucents;
        } else {
            framebufferBeforeTranslucents =
                    renderTargets.createGbufferFramebuffer(flippedAfterPrepare, programDirectives.getDrawBuffers());
            framebufferAfterTranslucents =
                    renderTargets.createGbufferFramebuffer(flippedAfterTranslucent, programDirectives.getDrawBuffers());
        }

        builder.bindAttributeLocation(11, "mc_Entity");
        builder.bindAttributeLocation(12, "mc_midTexCoord");
        builder.bindAttributeLocation(13, "at_tangent");
        builder.bindAttributeLocation(14, "at_midBlock");

        AlphaTestOverride alphaTestOverride = programDirectives.getAlphaTestOverride().orElse(null);

        List<BufferBlendOverride> bufferOverrides = new ArrayList<>();

        programDirectives.getBufferBlendOverrides().forEach(information -> {
            int index = Ints.indexOf(programDirectives.getDrawBuffers(), information.getIndex());
            if (index > -1) {
                bufferOverrides.add(new BufferBlendOverride(index, information.getBlendMode()));
            }
        });

        // Custom uniforms must be registered on the builder BEFORE build(), so that their locations
        // are known; afterwards the holder key is remapped to the built pass so pushes can find them.
        customUniforms.assignTo(builder);
        Pass pass = new Pass(builder.build(), framebufferBeforeTranslucents, framebufferAfterTranslucents, alphaTestOverride,
                programDirectives.getBlendModeOverride().orElse(id.getBlendModeOverride()), bufferOverrides, shadow);
        customUniforms.mapholderToPass(builder, pass);
        return pass;
    }

    @Override
    public void beginPostChain() {
        isPostChain = true;

        beginPass(null);
    }

    @Override
    public void endPostChain() {
        isPostChain = false;
    }

    @Override
    public void setIsMainBound(boolean bound) {
        isMainBound = bound;

        if (!isRenderingWorld || isRenderingFullScreenPass || isPostChain) {
            return;
        }

        if (bound) {
            // force refresh
            current = null;
        } else {
            beginPass(null);
        }
    }

    @Override
    public void destroy() {
        BlendModeOverride.restore();
        AlphaTestOverride.restore();

        // Restored from the build-2156 reference: drop the active pass and unbind the
        // program before destroying the pass programs (F1) — a destroyed program must
        // never remain current.
        current = null;
        Program.unbind();

        destroyPasses(table);

        // Destroy the composite rendering pipeline
        //
        // This destroys all the loaded composite programs as well.
        compositeRenderer.destroy();
        deferredRenderer.destroy();
        finalPassRenderer.destroy();
        centerDepthSampler.destroy();

        horizonRenderer.destroy();

        // Make sure that any custom framebuffers are not bound before destroying render targets
        org.lwjgl.opengl.GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, 0);
        org.lwjgl.opengl.GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, 0);
        org.lwjgl.opengl.GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);

        Minecraft.getMinecraft().getFramebuffer().bindFramebuffer(false);

        // Destroy our render targets
        //
        // While it's possible to just clear them instead and reuse them, we'd need to investigate whether or not this
        // would help performance.
        renderTargets.destroy();

        clearImages.forEach(ImageClearPass::destroy);
        customImages.forEach(GlImage::destroy);

        // Destroy the shadow composite programs before the shadow render targets they render into.
        if (shadowCompositeRenderer != null) {
            shadowCompositeRenderer.destroy();
        }

        // destroy the shadow render targets
        if (shadowRenderTargets != null) {
            shadowRenderTargets.destroy();
        }

        // Destroy custom textures and the static samplers (normals, specular, and noise)
        customTextureManager.destroy();

        // Destroy the color space converter (program + FBO + texture).
        // Restored 2026-09-27 (R5): without this call every shader reload leaks
        // one program, one framebuffer and one texture. Dropped from the tree
        // before the b2e622b73 snapshot (along with the destroy() methods below).
        colorSpaceConverter.destroy();

        // Destroy shadow compute programs (2026-09-27, R7): owned GL programs
        // that outlive the targets above; without this every reload leaks one
        // program per shadow compute stage (Complementary ships shadowcomp.csh).
        if (shadowComputes != null) {
            for (ComputeProgram computeProgram : shadowComputes) {
                if (computeProgram != null) {
                    computeProgram.destroy();
                }
            }
        }

        whitePixel.deleteGlTexture();
    }

    private void prepareRenderTargets() {
        // Make sure we're using texture unit 0 for this.
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);

        // TEMPORARY DEBUG: log the driver's texture unit limits once (first frame only).
        if (!glLimitsLogged) {
            glLimitsLogged = true;
            Iris.logger.info("[GL LIMITS] maxCombined={} maxVertex={} maxFragment={} maxDrawBuffers={}",
                    GL11.glGetInteger(GL20.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS),
                    GL11.glGetInteger(GL20.GL_MAX_VERTEX_TEXTURE_IMAGE_UNITS),
                    GL11.glGetInteger(GL20.GL_MAX_TEXTURE_IMAGE_UNITS),
                    GL11.glGetInteger(GL20.GL_MAX_DRAW_BUFFERS));
        }

        for (ImageClearPass clearImage : clearImages) {
            clearImage.execute();
        }

        Vector4f emptyClearColor = new Vector4f(1.0F);

        if (shadowRenderTargets != null) {
            if (packDirectives.getShadowDirectives().isShadowEnabled() == OptionalBoolean.FALSE) {
                if (shadowRenderTargets.isFullClearRequired()) {
                    shadowRenderTargets.onFullClear();
                    for (ClearPass clearPass : shadowClearPassesFull) {
                        clearPass.execute(emptyClearColor);
                    }
                }
            } else {
                // Clear depth first, regardless of any color clearing.
                shadowRenderTargets.getDepthSourceFb().bind();
                GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);

                ImmutableList<ClearPass> passes;

                for (ComputeProgram computeProgram : shadowComputes) {
                    if (computeProgram != null) {
                        computeProgram.dispatch(shadowMapResolution, shadowMapResolution);
                    }
                }

                if (shadowRenderTargets.isFullClearRequired()) {
                    passes = shadowClearPassesFull;
                    shadowRenderTargets.onFullClear();
                } else {
                    passes = shadowClearPasses;
                }

                for (ClearPass clearPass : passes) {
                    clearPass.execute(emptyClearColor);
                }
            }
        }

        Framebuffer main = Minecraft.getMinecraft().getFramebuffer();

        boolean changed = renderTargets.resizeIfNeeded(main.framebufferWidth,
                main.framebufferHeight, DepthBufferFormat.DEPTH, packDirectives);

        if (changed) {
            prepareRenderer.recalculateSizes();
            deferredRenderer.recalculateSizes();
            compositeRenderer.recalculateSizes();
            finalPassRenderer.recalculateSwapPassSize();

            customImages.forEach(image -> image.updateNewSize(main.framebufferWidth, main.framebufferHeight));

            this.clearPassesFull.forEach(clearPass -> renderTargets.destroyFramebuffer(clearPass.getFramebuffer()));
            this.clearPasses.forEach(clearPass -> renderTargets.destroyFramebuffer(clearPass.getFramebuffer()));

            this.clearPassesFull = ClearPassCreator.createClearPasses(renderTargets, true,
                    packDirectives.getRenderTargetDirectives());
            this.clearPasses = ClearPassCreator.createClearPasses(renderTargets, false,
                    packDirectives.getRenderTargetDirectives());
        }

        if (changed || IrisVideoSettings.colorSpace != currentColorSpace) {
            currentColorSpace = IrisVideoSettings.colorSpace;
            colorSpaceConverter.rebuildProgram(main.framebufferWidth, main.framebufferHeight, currentColorSpace);
        }

        final ImmutableList<ClearPass> passes;
        final boolean fullClear = renderTargets.isFullClearRequired();

        if (fullClear) {
            renderTargets.onFullClear();
            passes = clearPassesFull;
        } else {
            passes = clearPasses;
        }

        Vector3d fogColor3 = CapturedRenderingState.INSTANCE.getFogColor();

        // TEMPORARY PROBE 2026-11-02 - remove with the [HSTRIP] probe.
        // Kills or confirms "colortex0 is cleared every frame to a non-black fog colour".
        // If colortex0.shouldClear is false and fullClear is false, buffer 0 is absent from
        // `passes`, so the gbuffer keeps the colour of the last full clear forever and the
        // un-geometried sky wedge can never track the day cycle.
        if (debugStageFrameCounter == 600 || debugStageFrameCounter == 1200
                || debugStageFrameCounter == 1800 || debugStageFrameCounter == 2400) {
            PackRenderTargetDirectives.RenderTargetSettings settings =
                    packDirectives.getRenderTargetDirectives().getRenderTargetSettings().get(0);
            Iris.logger.info("[CLEAR] frame=" + debugStageFrameCounter + " fullClear=" + fullClear
                    + " passes=" + passes.size()
                    + " colortex0.shouldClear=" + (settings == null ? "absent" : settings.shouldClear())
                    + " fog=" + fogColor3.x + "," + fogColor3.y + "," + fogColor3.z);
        }

        // NB: The alpha value must be 1.0 here, or else you will get a bunch of bugs. Sildur's Vibrant Shaders
        //     will give you pink reflections and other weirdness if this is zero.
        Vector4f fogColor = new Vector4f((float) fogColor3.x, (float) fogColor3.y, (float) fogColor3.z, 1.0F);

        // The clears below depend on GL state that the previous frame (final pass, GUI, mods)
        // may have left behind. Force the state the clears need so a leaked depthMask(false),
        // colorMask(false) or scissor rect cannot silently void the gbuffer clears.
        GlStateManager.depthMask(true);
        GlStateManager.colorMask(true, true, true, true);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);

        for (ClearPass clearPass : passes) {
            clearPass.execute(fogColor);
        }

        // TEMPORARY DEBUG: verify the gbuffer color clear actually landed (first frame only).
        if (!postClearReadbackDone) {
            postClearReadbackDone = true;
            debugReadback("post-clear colortex0 MAIN", renderTargets.get(0).getMainTexture(),
                    renderTargets.getCurrentWidth(), renderTargets.getCurrentHeight());
        }

        // Clear the depth buffer. We own the depth texture (Minecraft's depth buffer is a
        // renderbuffer in 1.12.2, which can't be attached to our framebuffers or sampled by
        // shaders), so the vanilla depth clear doesn't touch it.
        renderTargets.clearDepth();

        // Reset framebuffer and viewport
        Minecraft.getMinecraft().getFramebuffer().bindFramebuffer(true);
    }

    private ComputeProgram[] createShadowComputes(ComputeSource[] compute, ProgramSet programSet) {
        ComputeProgram[] programs = new ComputeProgram[compute.length];
        for (int i = 0; i < programs.length; i++) {
            ComputeSource source = compute[i];
            if (source == null || !source.getSource().isPresent()) {
                continue;
            } else {
                ProgramBuilder builder;

                try {
                    builder = ProgramBuilder.beginCompute(source.getName(), source.getSource().orElse(null), IrisSamplers.WORLD_RESERVED_TEXTURE_UNITS);
                } catch (RuntimeException e) {
                    // TODO: Better error handling
                    throw new RuntimeException("Shader compilation failed!", e);
                }

                CommonUniforms.addCommonUniforms(builder, programSet.getPack().getIdMap(), programSet.getPackDirectives(), updateNotifier);

                Supplier<ImmutableSet<Integer>> flipped;

                flipped = () -> flippedBeforeShadow;

                TextureStage textureStage = TextureStage.GBUFFERS_AND_SHADOW;

                ProgramSamplers.CustomTextureSamplerInterceptor customTextureSamplerInterceptor =
                        ProgramSamplers.customTextureSamplerInterceptor(builder,
                                customTextureManager.getCustomTextureIdMap(textureStage));

                IrisSamplers.addRenderTargetSamplers(customTextureSamplerInterceptor, flipped, renderTargets, false);
                IrisImages.addRenderTargetImages(builder, flipped, renderTargets);
                IrisImages.addCustomSamplers(customTextureSamplerInterceptor, customImages);
                IrisImages.addCustomImages(builder, customImages);

            IrisSamplers.addLevelSamplers(customTextureSamplerInterceptor, this, whitePixel, new InputAvailability(true, true, false));

            // 2026-10-05 (PBRBIND verdict): the sodium terrain program samples the
            // PBR `normals` / `specular` maps, but shouldBindPBR was only ever set
            // in createPassInner (composite path) — which never sees those samplers,
            // and even there the check runs BEFORE addLevelSamplers. Result: the
            // flag stayed false forever, onBindTexture skipped the holder update,
            // currentNormalTexture stayed 0 and every PBR-sampling pack rendered
            // black terrain (BSL never samples them, so it worked). This MUST run
            // AFTER addLevelSamplers, which registers both names unconditionally.
            if (!shouldBindPBR) {
                shouldBindPBR = IrisSamplers.hasPBRSamplers(customTextureSamplerInterceptor);
            }

                IrisSamplers.addNoiseSampler(customTextureSamplerInterceptor, customTextureManager.getNoiseTexture());

                if (IrisSamplers.hasShadowSamplers(customTextureSamplerInterceptor)) {
                    if (shadowRenderTargets != null) {
                        IrisSamplers.addShadowSamplers(customTextureSamplerInterceptor, shadowRenderTargets);
                        IrisImages.addShadowColorImages(builder, shadowRenderTargets);
                    }
                }

                customUniforms.assignTo(builder);
                programs[i] = builder.buildCompute();
                customUniforms.mapholderToPass(builder, programs[i]);

                programs[i].setWorkGroupInfo(source.getWorkGroupRelative(), source.getWorkGroups());
            }
        }


        return programs;
    }

    @Override
    public void beginHand() {
        // TEMPORARY PROBE 2026-11-09: destination of the hand's blended write, before the draw.
        debugHandPreProbe();

        // We need to copy the current depth texture so that depthtex2 can contain the depth values for
        // all non-translucent content without the hand, as required.
        renderTargets.copyPreHandDepth();
        handDepthAvailable = true;
    }

    @Override
    public boolean isLevelRendering() {
        return isRenderingWorld;
    }

    // ==== TEMPORARY DEBUG: pipeline stage readback (remove after black-screen diagnosis) ====
    // Counter is advanced once per frame in finalizeLevelRendering; readbacks fire every 300 frames.
    private static int debugStageFrameCounter = 0;

    // TEMPORARY PROBE 2026-11-09: one global 5 s window for [HANDBLEND].
    private static long iris$lastHandBlendProbe = 0L;

    // TEMPORARY PROBE 2026-11-09 ([HAND-PRE]/[HANDFINAL], remove with the calls below).
    //
    // [HAND-PRE] samples colortex0 ALT over the same 64x64 block that [HAND] inspects, but at
    // beginHand(), i.e. before any hand geometry is submitted. This separates the two candidate
    // sources of the hand's NaN: if the block is NaN-free before the hand and has fresh NaNs
    // afterwards, gbuffers_hand itself produced them. If it is already NaN before, the hand's
    // SRC_ALPHA/ONE_MINUS_SRC_ALPHA write merely preserved a destination NaN (NaN * 0 == NaN in
    // IEEE), and the origin is the world/sky pass or a stale frame.
    private final float[] iris$handPreAlt = new float[64 * 64 * 4];
    private boolean iris$handPreValid = false;
    private int iris$handPreBx = -1;
    private int iris$handPreBy = -1;
    private int iris$handFinalX = -1;
    private int iris$handFinalY = -1;

    private boolean iris$handProbeFrame() {
        return debugStageFrameCounter <= 3 || debugStageFrameCounter % 300 == 0;
    }

    private void debugReadback(String label, int textureId, int width, int height) {
        debugReadbackAt(label, textureId, width, height, width / 2, height / 2);
    }

    private void debugReadbackAt(String label, int textureId, int width, int height, int x, int y) {
        if (debugStageFrameCounter % 600 != 0) {
            return;
        }
        // Save the current framebuffer bindings. The DSAUnsupported fallback used by this port
        // binds GL_FRAMEBUFFER/GL_READ_FRAMEBUFFER without restoring, and GlFramebuffer.destroy()
        // deletes the FBO while it is still bound. Both corrupt the pipeline's framebuffer state
        // and produce a per-frame GL 1286 (Invalid framebuffer operation) flood, so we must
        // restore the bindings before deleting the readback FBO.
        int drawBinding = GlStateManager.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int readBinding = GlStateManager.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        GlFramebuffer fb = null;
        try {
            fb = new GlFramebuffer();
            fb.addColorAttachment(0, textureId);
            fb.bindAsReadBuffer();
            fb.readBuffer(0);
            boolean complete = fb.isComplete();
            float[] pixels = new float[4];
            IrisRenderSystem.readPixels(x, y, 1, 1, GL11.GL_RGBA, GL11.GL_FLOAT, pixels);
            int err = GlStateManager.glGetError();
            Iris.logger.info("[READBACK] " + label + " at " + x + "," + y + " = " + pixels[0] + "," + pixels[1] + "," + pixels[2] + ","
                    + pixels[3] + " complete=" + complete + " glErr=" + err);
        } catch (Exception e) {
            Iris.logger.error("[READBACK] " + label + " readback failed", e);
        } finally {
            // Restore the pipeline's framebuffer bindings BEFORE deleting the readback FBO so that
            // glDeleteFramebuffers never runs while the FBO is bound.
            OpenGlHelper.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawBinding);
            OpenGlHelper.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readBinding);
            if (fb != null) {
                fb.destroy();
            }
        }
    }

    // TEMPORARY PROBE 2026-11-02 - remove with the call in beginLevelRendering.
    // Kills or confirms the statement "after the GL_VERTEX_ARRAY fix the horizon box writes
    // fragments into the wedge between the two vanilla sky planes". It reads a vertical strip
    // of colortex0 through the horizon immediately after the box draw and BEFORE the vanilla
    // sky, so the strip shows exactly what the box wrote. If the wedge rows still equal the
    // clear colour (or the fog colour it is cleared to), the box is still drawing nothing.
    private void debugReadbackHorizonStrip() {
        int width = renderTargets.getCurrentWidth();
        int height = renderTargets.getCurrentHeight();
        int x = width / 2;
        int y0 = (int) (height * 0.30D);
        int rows = (int) (height * 0.25D);
        int drawBinding = GlStateManager.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int readBinding = GlStateManager.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        GlFramebuffer fb = null;
        try {
            fb = new GlFramebuffer();
            fb.addColorAttachment(0, renderTargets.get(0).getMainTexture());
            fb.bindAsReadBuffer();
            fb.readBuffer(0);
            float[] pixels = new float[rows * 4];
            IrisRenderSystem.readPixels(x, y0, 1, rows, GL11.GL_RGBA, GL11.GL_FLOAT, pixels);
            Minecraft mc = Minecraft.getMinecraft();
            Vector3d fog = CapturedRenderingState.INSTANCE.getFogColor();
            Iris.logger.info("[HSTRIP] w=" + width + " h=" + height + " x=" + x + " y0=" + y0 + " rows=" + rows
                    + " eyeY=" + (mc.player == null ? -1.0F : mc.player.posY + mc.player.getEyeHeight())
                    + " pitch=" + (mc.player == null ? 0.0F : mc.player.rotationPitch)
                    + " fov=" + (mc.gameSettings == null ? 0.0F : mc.gameSettings.fovSetting)
                    + " fog=" + fog.x + "," + fog.y + "," + fog.z);
            for (int i = 0; i < 32; i++) {
                int row = (int) Math.round(i * (rows - 1) / 31.0D);
                int off = row * 4;
                Iris.logger.info("[HSTRIP] y=" + (y0 + row) + " rgb=" + pixels[off] + ","
                        + pixels[off + 1] + "," + pixels[off + 2]);
            }
        } catch (Exception e) {
            Iris.logger.error("[HSTRIP] failed", e);
        } finally {
            OpenGlHelper.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawBinding);
            OpenGlHelper.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readBinding);
            if (fb != null) {
                fb.destroy();
            }
        }
    }

    // TEMPORARY PROBE 2026-11-03 - remove with the calls in beginTranslucents and
    // finalizeLevelRendering.
    //
    // The earlier depth readback probe that lived here was INVALID: it bound a depth-only FBO
    // without selecting GL_NONE as the read buffer, so every read raised GL_INVALID_OPERATION
    // (1282) and returned no data. Its "300 identical pretrans-main/pretrans-notrans pairs" only
    // proved that both reads failed; the conclusion "the depth copy itself was correct" is DEAD.
    // Depth contents have never been measured in this port.
    //
    // This probe selects GL_NONE, and logs the framebuffer completeness and GL error next to the
    // values so a broken instrument cannot be mistaken for an empty depth buffer.
    //
    // It reads a 64x64 block at three screen points and reports (min depth, pixels below 1.0):
    //   ground - below the centre, should hit terrain in a normal first-person view
    //   centre - screen centre
    //   hand   - lower right, where the first-person hand is drawn
    // Sampled from mainDepth (depthtex0) and noTranslucents (depthtex1), which are exactly the
    // textures the composite samples. Ground/centre at "pre-translucent" prove the baseline;
    // the same points at "pre-composite" show what survived vanilla's depth clear before the hand.
    private void debugDepthProbe(String label) {
        if (debugStageFrameCounter % 600 != 0) {
            return;
        }

        int width = renderTargets.getCurrentWidth();
        int height = renderTargets.getCurrentHeight();
        int drawBinding = GlStateManager.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int readBinding = GlStateManager.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        GlFramebuffer fb = null;

        try {
            fb = new GlFramebuffer();
            fb.addDepthAttachment(renderTargets.getDepthTexture());
            fb.bindAsReadBuffer();
            GL11.glReadBuffer(GL11.GL_NONE);
            boolean complete = fb.isComplete();

            String main = debugDepthBlocks(width, height);
            int mainErr = GlStateManager.glGetError();

            fb.addDepthAttachment(renderTargets.getDepthTextureNoTranslucents().getTextureId());
            fb.bindAsReadBuffer();
            GL11.glReadBuffer(GL11.GL_NONE);

            String noTranslucents = debugDepthBlocks(width, height);
            int noTranslucentsErr = GlStateManager.glGetError();

            Minecraft mc = Minecraft.getMinecraft();
            Iris.logger.info("[DEPTH] " + label + " frame=" + debugStageFrameCounter
                    + " eyeY=" + (mc.player == null ? -1.0F : mc.player.posY + mc.player.getEyeHeight())
                    + " pitch=" + (mc.player == null ? 0.0F : mc.player.rotationPitch)
                    + " eye=" + net.coderbot.iris.uniforms.CommonUniforms.isEyeInWater()
                    + " depthMask=" + GlStateManager.glGetInteger(GL11.GL_DEPTH_WRITEMASK)
                    + " depthTest=" + GL11.glIsEnabled(GL11.GL_DEPTH_TEST)
                    + " complete=" + complete
                    + " main{" + main + "err=" + mainErr + "}"
                    + " noTrans{" + noTranslucents + "err=" + noTranslucentsErr + "}");
        } catch (Exception e) {
            Iris.logger.error("[DEPTH] " + label + " readback failed", e);
        } finally {
            OpenGlHelper.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawBinding);
            OpenGlHelper.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readBinding);

            if (fb != null) {
                fb.destroy();
            }
        }
    }

    private String debugDepthBlocks(int width, int height) {
        final int size = 64;
        final int[][] points = {
                {width / 2, height / 2},
                {width / 2, height / 4},
                {width * 3 / 4, height / 5}
        };
        final String[] names = {"centre", "ground", "hand"};
        float[] pixels = new float[size * size];
        StringBuilder result = new StringBuilder();

        for (int i = 0; i < points.length; i++) {
            int x = Math.max(0, Math.min(width - size, points[i][0] - size / 2));
            int y = Math.max(0, Math.min(height - size, points[i][1] - size / 2));

            IrisRenderSystem.readPixels(x, y, size, size, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, pixels);

            float min = 1.0F;
            int below = 0;

            for (float value : pixels) {
                if (value < min) {
                    min = value;
                }

                if (value < 0.99999F) {
                    below++;
                }
            }

            result.append(names[i]).append("(min=").append(min).append(",below=")
                    .append(below).append('/').append(size * size).append(") ");
        }

        return result.toString();
    }

    // TEMPORARY PROBE 2026-11-09 ([HAND-PRE]): see the field comment above. Reads colortex0 ALT
    // over the probe block before the hand is submitted; no other texture is touched.
    private void debugHandPreProbe() {
        iris$handPreValid = false;

        if (!iris$handProbeFrame() || renderTargets.getRenderTargetCount() <= 6) {
            return;
        }

        int width = renderTargets.getCurrentWidth();
        int height = renderTargets.getCurrentHeight();
        final int size = 64;
        int bx = Math.max(0, Math.min(width - size, width * 3 / 4 - size / 2));
        int by = Math.max(0, Math.min(height - size, height / 5 - size / 2));

        int drawBinding = GlStateManager.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int readBinding = GlStateManager.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        GlFramebuffer fb = null;

        try {
            fb = new GlFramebuffer();
            fb.addColorAttachment(0, renderTargets.get(0).getAltTexture());
            fb.bindAsReadBuffer();
            fb.readBuffer(0);
            IrisRenderSystem.readPixels(bx, by, size, size, GL11.GL_RGBA, GL11.GL_FLOAT, iris$handPreAlt);
            int err = GlStateManager.glGetError();

            int nan = 0;
            for (int i = 0; i < iris$handPreAlt.length; i += 4) {
                if (iris$isNan3(iris$handPreAlt, i)) {
                    nan++;
                }
            }

            iris$handPreBx = bx;
            iris$handPreBy = by;
            iris$handPreValid = true;

            Iris.logger.info("[HAND-PRE] frame=" + debugStageFrameCounter + " block=" + bx + "," + by
                    + " nanAlt=" + nan + "/" + (size * size) + " err=" + err);
        } catch (Exception e) {
            Iris.logger.error("[HAND-PRE] readback failed", e);
        } finally {
            OpenGlHelper.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawBinding);
            OpenGlHelper.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readBinding);

            if (fb != null) {
                fb.destroy();
            }
        }
    }

    private static boolean iris$isNan3(float[] data, int offset) {
        return Float.isNaN(data[offset]) || Float.isNaN(data[offset + 1]) || Float.isNaN(data[offset + 2]);
    }

    private int debugBlockAt(List<GlFramebuffer> created, int textureId, int x, int y, int size, float[] out) {
        GlFramebuffer fb = new GlFramebuffer();
        created.add(fb);
        fb.addColorAttachment(0, textureId);
        fb.bindAsReadBuffer();
        fb.readBuffer(0);
        IrisRenderSystem.readPixels(x, y, size, size, GL11.GL_RGBA, GL11.GL_FLOAT, out);
        return GlStateManager.glGetError();
    }

    // TEMPORARY PROBE 2026-11-09 ([HANDFINAL]): see the call site in finalizeLevelRendering.
    private void debugFinalAt(int x, int y) {
        Framebuffer mainFb = Minecraft.getMinecraft().getFramebuffer();
        int drawBinding = GlStateManager.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int readBinding = GlStateManager.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        GlFramebuffer fb = null;

        try {
            fb = new GlFramebuffer();
            fb.addColorAttachment(0, mainFb.framebufferTexture);
            fb.bindAsReadBuffer();
            fb.readBuffer(0);
            boolean complete = fb.isComplete();
            float[] pixels = new float[4];
            IrisRenderSystem.readPixels(x, y, 1, 1, GL11.GL_RGBA, GL11.GL_FLOAT, pixels);
            int err = GlStateManager.glGetError();

            // The counter is incremented before this probe runs, so report the frame the [HAND]
            // probe measured, not the current one (they differed by one in earlier logs).
            Iris.logger.info("[HANDFINAL] frame=" + (debugStageFrameCounter - 1) + " at=" + x + "," + y
                    + " rgba{" + pixels[0] + "," + pixels[1] + "," + pixels[2] + "," + pixels[3] + "}"
                    + " complete=" + complete + " err=" + err);
        } catch (Exception e) {
            Iris.logger.error("[HANDFINAL] readback failed", e);
        } finally {
            OpenGlHelper.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawBinding);
            OpenGlHelper.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readBinding);

            if (fb != null) {
                fb.destroy();
            }
        }
    }

    // ==== TEMPORARY PROBE 2026-11-09: hand gbuffer readback (remove with the call in
    // finalizeLevelRendering). ==========================================================
    //
    // Reads the closest pixel of the lower-right hand block from the depth texture, then
    // reports what the composite is about to sample at that exact pixel.
    //
    // Kill conditions, stated up front:
    //   colortex0 alpha < 1 at the hand pixel      -> the hand's gbuffer write is translucent
    //   colortex6.g*255 != 254                      -> the pack's TAA will reproject the hand
    //   main variant != alt variant at the pixel    -> the hand wrote the wrong buffer variant
    //   depth <= 0.99999 but colortex0 all zero     -> the hand wrote no colour at all
    private void debugHandProbe() {
        if (!iris$handProbeFrame()) {
            return;
        }

        iris$handFinalX = -1;
        iris$handFinalY = -1;

        if (renderTargets.getRenderTargetCount() <= 6) {
            Iris.logger.info("[HAND] frame=" + debugStageFrameCounter + " skipped: only "
                    + renderTargets.getRenderTargetCount() + " render targets");
            return;
        }

        int width = renderTargets.getCurrentWidth();
        int height = renderTargets.getCurrentHeight();
        final int size = 64;
        int bx = Math.max(0, Math.min(width - size, width * 3 / 4 - size / 2));
        int by = Math.max(0, Math.min(height - size, height / 5 - size / 2));

        int drawBinding = GlStateManager.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int readBinding = GlStateManager.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        List<GlFramebuffer> created = new ArrayList<>();

        try {
            float[] depth = new float[size * size];
            GlFramebuffer depthFb = new GlFramebuffer();
            created.add(depthFb);
            depthFb.addDepthAttachment(renderTargets.getDepthTexture());
            depthFb.bindAsReadBuffer();
            GL11.glReadBuffer(GL11.GL_NONE);
            IrisRenderSystem.readPixels(bx, by, size, size, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, depth);
            int depthErr = GlStateManager.glGetError();

            int best = -1;
            float bestZ = 1.0F;

            for (int i = 0; i < depth.length; i++) {
                if (depth[i] < bestZ) {
                    bestZ = depth[i];
                    best = i;
                }
            }

            if (best < 0) {
                Iris.logger.info("[HAND] frame=" + debugStageFrameCounter + " block=" + bx + "," + by
                        + " empty (no pixel below 1.0) depthErr=" + depthErr);
                return;
            }

            int px = bx + best % size;
            int py = by + best / size;

            float[] z1 = new float[1];
            GlFramebuffer z1Fb = new GlFramebuffer();
            created.add(z1Fb);
            z1Fb.addDepthAttachment(renderTargets.getDepthTextureNoTranslucents().getTextureId());
            z1Fb.bindAsReadBuffer();
            GL11.glReadBuffer(GL11.GL_NONE);
            IrisRenderSystem.readPixels(px, py, 1, 1, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, z1);
            int z1Err = GlStateManager.glGetError();

            String c0main = debugColorAt(created, renderTargets.get(0).getMainTexture(), px, py);
            String c0alt = debugColorAt(created, renderTargets.get(0).getAltTexture(), px, py);
            String c6main = debugColorAt(created, renderTargets.get(6).getMainTexture(), px, py);
            String c6alt = debugColorAt(created, renderTargets.get(6).getAltTexture(), px, py);
            // TEMPORARY PROBE 2026-11-10: Sildur's writes the hand colour to colortex5
            // (gbuffers_textured DRAWBUFFERS:56); without this its hand is unmeasured.
            String c5main = debugColorAt(created, renderTargets.get(5).getMainTexture(), px, py);
            String c5alt = debugColorAt(created, renderTargets.get(5).getAltTexture(), px, py);

            String preAlt = "n/a";
            int nanPre = -1;
            int nanPost = -1;
            int nanNew = -1;

            if (iris$handPreValid && bx == iris$handPreBx && by == iris$handPreBy) {
                float[] post = new float[size * size * 4];
                int blockErr = debugBlockAt(created, renderTargets.get(0).getAltTexture(), bx, by, size, post);

                nanPre = 0;
                nanPost = 0;
                nanNew = 0;

                for (int i = 0; i < post.length; i += 4) {
                    boolean wasNan = iris$isNan3(iris$handPreAlt, i);
                    boolean isNan = iris$isNan3(post, i);

                    if (wasNan) {
                        nanPre++;
                    }

                    if (isNan) {
                        nanPost++;
                    }

                    if (!wasNan && isNan) {
                        nanNew++;
                    }
                }

                int preIndex = ((py - by) * size + (px - bx)) * 4;
                preAlt = iris$handPreAlt[preIndex] + "," + iris$handPreAlt[preIndex + 1] + ","
                        + iris$handPreAlt[preIndex + 2] + "," + iris$handPreAlt[preIndex + 3]
                        + " blockErr=" + blockErr;
            }

            iris$handFinalX = px;
            iris$handFinalY = py;

            Iris.logger.info("[HAND] frame=" + debugStageFrameCounter + " at=" + px + "," + py
                    + " z0=" + bestZ + " z1=" + z1[0]
                    + " c0main{" + c0main + "} c0alt{" + c0alt + "}"
                    + " c5main{" + c5main + "} c5alt{" + c5alt + "}"
                    + " c6main{" + c6main + "} c6alt{" + c6alt + "}"
                    + " nanPre=" + nanPre + " nanPost=" + nanPost + " nanNew=" + nanNew
                    + " preAlt{" + preAlt + "}"
                    + " depthErr=" + depthErr + " z1Err=" + z1Err
                    + " flippedAfterTranslucent=" + flippedAfterTranslucent);
        } catch (Exception e) {
            Iris.logger.error("[HAND] readback failed", e);
        } finally {
            OpenGlHelper.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawBinding);
            OpenGlHelper.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readBinding);

            for (GlFramebuffer fb : created) {
                fb.destroy();
            }
        }
    }

    private String debugColorAt(List<GlFramebuffer> created, int textureId, int x, int y) {
        GlFramebuffer fb = new GlFramebuffer();
        created.add(fb);
        fb.addColorAttachment(0, textureId);
        fb.bindAsReadBuffer();
        fb.readBuffer(0);
        boolean complete = fb.isComplete();
        float[] pixels = new float[4];
        IrisRenderSystem.readPixels(x, y, 1, 1, GL11.GL_RGBA, GL11.GL_FLOAT, pixels);
        int err = GlStateManager.glGetError();

        return pixels[0] + "," + pixels[1] + "," + pixels[2] + "," + pixels[3]
                + " complete=" + complete + " err=" + err;
    }

    @Override
    public void beginTranslucents() {
        isBeforeTranslucent = false;

        // TEMPORARY PROBE 2026-11-03: baseline depth before any translucent is drawn and before
        // the pre-translucent copy. If "ground"/"centre" are 1.0 here too, the probe itself is
        // broken and no reading from it may be used.
        debugDepthProbe("pre-translucent");

        // We need to copy the current depth texture so that depthtex1 can contain the depth values for
        // all non-translucent content, as required.
        renderTargets.copyPreTranslucentDepth();

        // TEMPORARY PROBE 2026-11-03: proves whether the copy produced a second populated texture.
        debugDepthProbe("post-copy");

        // needed to remove blend mode overrides and similar
        beginPass(null);

        isRenderingFullScreenPass = true;

        if (debugStageFrameCounter % 6000 == 0) {
            Iris.logger.info("[READBACK] beginTranslucents called (deferredRenderer passes={}, frame={})",
                    deferredRenderer == null ? -1 : deferredRenderer.getPassCount(), debugStageFrameCounter);
        }

        deferredRenderer.renderAll();

        if (debugStageFrameCounter % 6000 == 0) {
            debugReadback("after-deferred colortex0 MAIN", renderTargets.get(0).getMainTexture(),
                    renderTargets.getCurrentWidth(), renderTargets.getCurrentHeight());
            debugReadback("after-deferred colortex0 ALT", renderTargets.get(0).getAltTexture(),
                    renderTargets.getCurrentWidth(), renderTargets.getCurrentHeight());
        }

        GlStateManager.enableBlend();
        GlStateManager.enableAlpha();

        // TEMPORARY DEBUG (restored from the deployed build): raw GL depth state at the probe
        // point. Killed the "water layer writes depth" hypothesis (writemask=false, func=515).
        if (debugStageFrameCounter % 6000 == 0) {
            boolean writemask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
            boolean test = GL11.glGetBoolean(GL11.GL_DEPTH_TEST);
            int func = GlStateManager.glGetInteger(GL11.GL_DEPTH_FUNC);
            Iris.logger.info("[DEPTHSTATE] writemask=" + writemask + " test=" + test + " func=" + func);
        }

        // note: we are careful not to touch the lightmap texture unit or overlay color texture unit here,
        // so we don't need to do anything to restore them if needed.
        //
        // Previous versions of the code tried to "restore" things by enabling the lightmap & overlay color
        // but that actually broke rendering of clouds and rain by making them appear red in the case of
        // a pack not overriding those shader programs.
        //
        // Not good!

        isRenderingFullScreenPass = false;
    }

    // Called from MixinRenderGlobal.iris$endTerrainLayer when the TRANSLUCENT layer returns.
    // The post-translucent depth readbacks were removed together with pretrans-*: they were
    // the source of the spurious GL 1282, and the pre/post comparison had already proved the
    // copy correct.
    @Override
    public void debugPostTranslucent() {
    }

    @Override
    public void renderShadows(LevelRenderer levelRenderer, ActiveRenderInfo playerCamera) {
        if (shouldRenderPrepareBeforeShadow) {
            isRenderingFullScreenPass = true;

            prepareRenderer.renderAll();

            isRenderingFullScreenPass = false;
        }

        if (shadowRenderer != null) {
            isRenderingShadow = true;

            shadowRenderer.renderShadows(levelRenderer, playerCamera);

            // needed to remove blend mode overrides and similar
            beginPass(null);
            isRenderingShadow = false;
        }

        if (!shouldRenderPrepareBeforeShadow) {
            isRenderingFullScreenPass = true;

            prepareRenderer.renderAll();

            isRenderingFullScreenPass = false;
        }
    }

    @Override
    public void addDebugText(List<String> messages) {
        messages.add("");

        if (shadowRenderer != null) {
            shadowRenderer.addDebugText(messages);
        } else {
            messages.add("[Iris] Shadow Maps: not used by shader pack");
        }
    }

    @Override
    public OptionalInt getForcedShadowRenderDistanceChunksForDisplay() {
        return forcedShadowRenderDistanceChunks;
    }

    @Override
    public void beginLevelRendering() {
        isRenderingFullScreenPass = false;
        isRenderingWorld = true;
        isBeforeTranslucent = true;
        isMainBound = true;
        isPostChain = false;
        phase = WorldRenderingPhase.NONE;
        overridePhase = null;
        HandRenderer.INSTANCE.getBufferSource().resetDrawCalls();

        checkWorld();

        if (!isRenderingWorld) {
            Iris.logger.warn("beginWorldRender was called but we are not currently rendering a world?");
            return;
        }

        if (current != null) {
            throw new IllegalStateException("Called beginLevelRendering but level rendering appears to still be in progress?");
        }

        updateNotifier.onNewFrame();

        // Custom uniform expressions are evaluated once per frame, after the notifier has refreshed
        // its frame-bound inputs (world time, camera, matrices) and before any pass draws.
        customUniforms.update();

        // Get ready for world rendering
        prepareRenderTargets();

        // 2026-10-31: the horizon box is position-only geometry, but the sticky input
        // availability still carries texture=true from the previous frame's endSky().
        // In 1.12.2 the program is selected from that availability (not from the vanilla
        // render type), so without this the box was drawn with gbuffers_skytextured:
        // packs only paint the sun/moon there and the horizon band stayed black.
        // Modern Iris draws the horizon box through RenderPipelines.SKY == SKY_BASIC.
        setInputs(new InputAvailability(false, false, false));

        setPhase(WorldRenderingPhase.SKY);

        // Render our horizon box before actual sky rendering to avoid being broken by mods that do weird things
        // while rendering the sky.
        //
        // A lot of dimension mods touch sky rendering, FabricSkyboxes injects at HEAD and cancels, etc.
        // In 1.12.2, there is no DimensionSpecialEffects.SkyType concept.
        // The horizon renderer should render in normal dimensions (overworld-like).
        {
            GlStateManager.disableTexture2D();
            GlStateManager.depthMask(false);

            Vector3d fogColor = CapturedRenderingState.INSTANCE.getFogColor();
            GlStateManager.color((float) fogColor.x, (float) fogColor.y, (float) fogColor.z);

            horizonRenderer.renderHorizon(CapturedRenderingState.INSTANCE.getGbufferModelView());

            GlStateManager.depthMask(true);
            GlStateManager.enableTexture2D();
        }

        // TEMPORARY PROBE 2026-11-02 - remove together with debugReadbackHorizonStrip().
        // Fires at frames 600/1200/1800/2400 (frame 0 is the loading frame and is not
        // representative - that is what made the one-shot "post-clear" readback show 0,0,0,1).
        if (debugStageFrameCounter == 600 || debugStageFrameCounter == 1200
                || debugStageFrameCounter == 1800 || debugStageFrameCounter == 2400) {
            debugReadbackHorizonStrip();
        }
    }

    @Override
    public void finalizeLevelRendering() {
        checkWorld();

        if (!isRenderingWorld) {
            Iris.logger.warn("finalizeWorldRendering was called but we are not currently rendering a world?");
            return;
        }

        // In 1.16.5 Iris the solid hand is drawn before beginTranslucents(), so depthtex1 already
        // contains it. 1.12.2 draws it after the translucent layer, so refresh that copy here.
        if (handDepthAvailable) {
            handDepthAvailable = false;
            renderTargets.copyPostHandDepth();
        }

        // TEMPORARY PROBE 2026-11-03: the depth the composite is about to sample, after the hand
        // and after the refresh above. Verifies that depthtex1 now contains the hand.
        debugDepthProbe("pre-composite");

        // TEMPORARY PROBE 2026-11-09: hand gbuffer contents at the closest hand pixel.
        debugHandProbe();

        beginPass(null);

        isRenderingWorld = false;
        phase = WorldRenderingPhase.NONE;
        overridePhase = null;

        isRenderingFullScreenPass = true;

        debugStageFrameCounter++;

        centerDepthSampler.sampleCenterDepth();

        compositeRenderer.renderAll();

        if (debugStageFrameCounter % 600 == 0) {
            Iris.logger.info("[COMPOSITE] err = {}", GlStateManager.glGetError());
        }

        finalPassRenderer.renderFinalPass();

        if (debugStageFrameCounter % 600 == 0) {
            Iris.logger.info("[FINAL] err = {}", GlStateManager.glGetError());
        }

        colorSpaceConverter.process(Minecraft.getMinecraft().getFramebuffer().framebufferTexture);

        // TEMPORARY PROBE 2026-11-09 ([HANDFINAL]): the exact pixel [HAND] inspected, read from the
        // vanilla framebuffer after the final pass and the colour-space conversion. If this equals
        // the world colour reported as c0main, the hand is not displayed at all; if it is black,
        // the hand is displayed but its colour is NaN (unorm conversion of NaN is undefined, usually 0).
        if (iris$handFinalX >= 0 && iris$handProbeFrame()) {
            Framebuffer mainFb = Minecraft.getMinecraft().getFramebuffer();
            int fx = Math.max(0, Math.min(iris$handFinalX, mainFb.framebufferWidth - 1));
            int fy = Math.max(0, Math.min(iris$handFinalY, mainFb.framebufferHeight - 1));
            debugFinalAt(fx, fy);
        }

        if (debugStageFrameCounter % 6000 == 0) {
            debugReadback("after-composite colortex0 MAIN", renderTargets.get(0).getMainTexture(),
                    renderTargets.getCurrentWidth(), renderTargets.getCurrentHeight());
            debugReadback("after-composite colortex0 ALT", renderTargets.get(0).getAltTexture(),
                    renderTargets.getCurrentWidth(), renderTargets.getCurrentHeight());
            Framebuffer mainFb = Minecraft.getMinecraft().getFramebuffer();
            debugReadback("after-final main framebuffer", mainFb.framebufferTexture,
                    mainFb.framebufferWidth, mainFb.framebufferHeight);
        }

        isRenderingFullScreenPass = false;
    }

    @Override
    public SodiumTerrainPipeline getSodiumTerrainPipeline() {
        return sodiumTerrainPipeline;
    }

    @Override
    public FrameUpdateNotifier getFrameUpdateNotifier() {
        return updateNotifier;
    }

    @Override
    public WorldRenderingPhase getPhase() {
        if (overridePhase != null) {
            return overridePhase;
        }

        return phase;
    }

    @Override
    public void setPhase(WorldRenderingPhase phase) {
        this.phase = phase;

        // TEMPORARY DEBUG: read colortex0 right after the sky phase (the game sets
        // TERRAIN_SOLID at the HEAD of renderBlockLayer(SOLID), i.e. after the sky pass
        // and before the first terrain pass). Distinguishes "sky never wrote the gbuffer"
        // from "terrain overwrote/never wrote it".
        if (phase == WorldRenderingPhase.TERRAIN_SOLID && debugStageFrameCounter % 30 == 0) {
            debugReadback("after-sky colortex0 MAIN", renderTargets.get(0).getMainTexture(),
                    renderTargets.getCurrentWidth(), renderTargets.getCurrentHeight());
            debugReadback("after-sky colortex0 ALT", renderTargets.get(0).getAltTexture(),
                    renderTargets.getCurrentWidth(), renderTargets.getCurrentHeight());
            debugReadbackAt("after-sky colortex0 MAIN ground", renderTargets.get(0).getMainTexture(),
                    renderTargets.getCurrentWidth(), renderTargets.getCurrentHeight(),
                    renderTargets.getCurrentWidth() / 2, renderTargets.getCurrentHeight() * 3 / 4);
        }

        GbufferPrograms.runPhaseChangeNotifier();
    }

    private static int syncCallCount = 0;
    private static boolean postClearReadbackDone = false;
    private static boolean glLimitsLogged = false;

    @Override
    public void syncProgram() {
        if (syncCallCount < 20) {
            Iris.logger.info("[SYNC DEBUG #{}] isRenderingWorld={} isRenderingFullScreenPass={} isPostChain={} isMainBound={} sodiumTerrain={} phase={} overridePhase={} inputs={} current={}",
                    syncCallCount, isRenderingWorld, isRenderingFullScreenPass, isPostChain, isMainBound,
                    sodiumTerrainRendering, phase, overridePhase, inputs, current);
            syncCallCount++;
        }
        matchPass();

        // ==== TEMPORARY PROBE 2026-11-09 ([HANDBLEND], remove after the hand-transparency slice) ====
        // Logged immediately before the draw call for the current hand phase, i.e. at the state
        // the hand's quads are actually submitted with.
        // Kill condition for evidence-log:747: blend=true with SRC_ALPHA/ONE_MINUS_SRC_ALPHA here
        // means the hand's gbuffer write IS blended with the world despite the shader writing
        // alpha 1.0. blend=false (or an override) means the earlier DEAD entry stands.
        if (phase == WorldRenderingPhase.HAND_SOLID || phase == WorldRenderingPhase.HAND_TRANSLUCENT) {
            long now = System.currentTimeMillis();

            if (now - iris$lastHandBlendProbe >= 5000L) {
                iris$lastHandBlendProbe = now;
                Iris.logger.info("[HANDBLEND] phase={} blend={} src={} dst={} locked={} pass={} program={}",
                        phase,
                        GL11.glIsEnabled(GL11.GL_BLEND),
                        GlStateManager.glGetInteger(GL11.GL_BLEND_SRC),
                        GlStateManager.glGetInteger(GL11.GL_BLEND_DST),
                        net.coderbot.iris.gl.blending.BlendModeStorage.isBlendLocked(),
                        current == null ? "null" : current.debugName,
                        current == null || current.getProgram() == null ? "null" : current.getProgram().getProgramId());
            }
        }

        // ==== TEMPORARY PROBE 2026-11-10 ([HANDUNI], remove after the hand-NaN slice) ====
        // Reads back the uniform values the hand program actually holds at the draw state.
        // Kill condition: a NaN/zero gbufferProjectionInverse or gbufferModelViewInverse, or a
        // NaN sunPosition/cameraPosition, names the bad port-supplied input directly. If every
        // uniform is finite, the search goes back into the shader body.
        if (phase == WorldRenderingPhase.HAND_SOLID) {
            debugHandUniforms(current);
        }
    }

    // TEMPORARY PROBE 2026-11-10 ([HANDUNI]): one global 5 s window, deliberately not per program.
    private static long iris$lastHandUniformProbe = 0L;

    private void debugHandUniforms(Pass pass) {
        long now = System.currentTimeMillis();

        if (now - iris$lastHandUniformProbe < 5000L) {
            return;
        }

        iris$lastHandUniformProbe = now;

        if (pass == null || pass.getProgram() == null) {
            Iris.logger.info("[HANDUNI] frame={} phase={} pass=null (no program)",
                    debugStageFrameCounter, phase);
            return;
        }

        int program = pass.getProgram().getProgramId();
        int previous = GlStateManager.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        OpenGlHelper.glUseProgram(program);

        StringBuilder sb = new StringBuilder(512);
        sb.append("[HANDUNI] frame=").append(debugStageFrameCounter)
                .append(" phase=").append(phase)
                .append(" prog=").append(program)
                .append(" pass=").append(pass.debugName);

        iris$appendMatUniform(sb, program, "gbufferProjectionInverse");
        iris$appendMatUniform(sb, program, "gbufferModelViewInverse");
        iris$appendMatUniform(sb, program, "gbufferProjection");
        iris$appendMatUniform(sb, program, "gbufferModelView");
        iris$appendMatUniform(sb, program, "shadowProjection");
        iris$appendMatUniform(sb, program, "shadowModelView");
        iris$appendVecUniform(sb, program, "sunPosition", 3);
        iris$appendVecUniform(sb, program, "cameraPosition", 3);
        iris$appendVecUniform(sb, program, "viewWidth", 1);
        iris$appendVecUniform(sb, program, "viewHeight", 1);

        int err = GlStateManager.glGetError();
        sb.append(" err=").append(err);

        OpenGlHelper.glUseProgram(previous);
        Iris.logger.info(sb.toString());
    }

    private static void iris$appendMatUniform(StringBuilder sb, int program, String name) {
        int location = GL20.glGetUniformLocation(program, name);
        sb.append(' ').append(name).append('=');

        if (location < 0) {
            sb.append("absent");
            return;
        }

        FloatBuffer buffer = BufferUtils.createFloatBuffer(16);
        // LWJGL 2 exposes this as glGetUniform, not glGetUniformfv.
        GL20.glGetUniform(program, location, buffer);

        int bad = 0;

        for (int i = 0; i < 16; i++) {
            float value = buffer.get(i);

            if (Float.isNaN(value) || Float.isInfinite(value)) {
                bad++;
            }
        }

        sb.append("bad=").append(bad)
                .append(" diag=").append(buffer.get(0)).append('/').append(buffer.get(5))
                .append('/').append(buffer.get(10)).append('/').append(buffer.get(15))
                .append(" col3=").append(buffer.get(12)).append('/').append(buffer.get(13))
                .append('/').append(buffer.get(14));
    }

    private static void iris$appendVecUniform(StringBuilder sb, int program, String name, int count) {
        int location = GL20.glGetUniformLocation(program, name);
        sb.append(' ').append(name).append('=');

        if (location < 0) {
            sb.append("absent");
            return;
        }

        FloatBuffer buffer = BufferUtils.createFloatBuffer(count);
        // LWJGL 2 exposes this as glGetUniform, not glGetUniformfv.
        GL20.glGetUniform(program, location, buffer);

        sb.append('(');

        for (int i = 0; i < count; i++) {
            float value = buffer.get(i);

            if (i > 0) {
                sb.append(',');
            }

            if (Float.isNaN(value)) {
                sb.append("NaN");
            } else if (Float.isInfinite(value)) {
                sb.append(value > 0 ? "+Inf" : "-Inf");
            } else {
                sb.append(value);
            }
        }

        sb.append(')');
    }

    @Override
    public void beginSodiumTerrainRendering() {
        sodiumTerrainRendering = true;
        syncProgram();

    }

    @Override
    public void endSodiumTerrainRendering() {
        sodiumTerrainRendering = false;
        current = null;
        syncProgram();

        // TEMPORARY DEBUG: read colortex0 immediately after the terrain pass, before the
        // deferred passes overwrite it. Distinguishes "terrain wrote black" from
        // "composite turned good terrain data black".
        if (debugStageFrameCounter % 600 == 0) {
            int drawFb = GlStateManager.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            int fbStatus = OpenGlHelper.glCheckFramebufferStatus(GL30.GL_DRAW_FRAMEBUFFER);
            int err = GlStateManager.glGetError();
            int curProg = GlStateManager.glGetInteger(GL20.GL_CURRENT_PROGRAM);
            int drawBuf0 = GlStateManager.glGetInteger(GL20.GL_DRAW_BUFFER0);
            Framebuffer main = Minecraft.getMinecraft().getFramebuffer();
            int depthTex = renderTargets.getDepthTexture();
            int depthFmt = TextureInfoCache.INSTANCE.getInfo(depthTex).getInternalFormat();
            int mainColorFmt = TextureInfoCache.INSTANCE.getInfo(main.framebufferTexture).getInternalFormat();
            // Check A: which texture is actually attached to the terrain FBO's color attachment 0?
            int attachedTex = GL30.glGetFramebufferAttachmentParameter(GL30.GL_DRAW_FRAMEBUFFER,
                    GL30.GL_COLOR_ATTACHMENT0, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
            // Check B: viewport vs gbuffer size, and the color write mask.
            // LWJGL 2 quirk: glGetInteger(GL_VIEWPORT) requires a 16-element buffer,
            // and all LWJGL 2 buffer args must be DIRECT buffers.
            IntBuffer viewport = BufferUtils.createIntBuffer(16);
            GL11.glGetInteger(GL11.GL_VIEWPORT, viewport);
            ByteBuffer colorMask = BufferUtils.createByteBuffer(16);
            GL11.glGetBoolean(GL11.GL_COLOR_WRITEMASK, colorMask);
            Iris.logger.info("[TERRAIN FB] drawFb=" + drawFb + " status=0x" + Integer.toHexString(fbStatus)
                    + " attachedTex=" + attachedTex
                    + " colortex0Main=" + renderTargets.get(0).getMainTexture()
                    + " colortex0Alt=" + renderTargets.get(0).getAltTexture()
                    + " depthTex=" + depthTex + " depthFmt=0x" + Integer.toHexString(depthFmt)
                    + " mainDepth=" + main.depthBuffer + " mainColor=" + main.framebufferTexture
                    + " mainColorFmt=0x" + Integer.toHexString(mainColorFmt)
                    + " curProg=" + curProg + " drawBuf0=0x" + Integer.toHexString(drawBuf0)
                    + " viewport=" + viewport.get(0) + "," + viewport.get(1) + "," + viewport.get(2) + "," + viewport.get(3)
                    + " gbufSize=" + renderTargets.getCurrentWidth() + "x" + renderTargets.getCurrentHeight()
                    + " colorMask=" + (colorMask.get(0) != 0) + "," + (colorMask.get(1) != 0) + ","
                    + (colorMask.get(2) != 0) + "," + (colorMask.get(3) != 0)
                    + " err=" + err);
            debugReadback("after-terrain colortex0 MAIN", renderTargets.get(0).getMainTexture(),
                    renderTargets.getCurrentWidth(), renderTargets.getCurrentHeight());
            debugReadback("after-terrain colortex0 ALT", renderTargets.get(0).getAltTexture(),
                    renderTargets.getCurrentWidth(), renderTargets.getCurrentHeight());
            debugReadbackAt("after-terrain colortex0 MAIN ground", renderTargets.get(0).getMainTexture(),
                    renderTargets.getCurrentWidth(), renderTargets.getCurrentHeight(),
                    renderTargets.getCurrentWidth() / 2, renderTargets.getCurrentHeight() * 3 / 4);
        }
    }

    @Override
    public void setOverridePhase(WorldRenderingPhase phase) {
        this.overridePhase = phase;

        GbufferPrograms.runPhaseChangeNotifier();
    }

    @Override
    public void setInputs(InputAvailability availability) {
        this.inputs = availability;
    }

    @Override
    public void setSpecialCondition(SpecialCondition special) {
        this.special = special;
    }

    @Override
    public RenderTargetStateListener getRenderTargetStateListener() {
        return this;
    }

    @Override
    public int getCurrentNormalTexture() {
        return currentNormalTexture;
    }

    @Override
    public int getCurrentSpecularTexture() {
        return currentSpecularTexture;
    }

    @Override
    public void onBindTexture(int id) {
        // TEMPORARY probe (2026-09-27, cleanup with the PBR-black verdict; re-armed
        // 2026-09-29 for world phase): the Unbound normals view shows pure black
        // with alpha intact, i.e. normalM == (-1,-1,-1) on every face. Only an
        // all-black `normals` sample does that. 29.09 startup run proved the bind
        // hook itself ALIVE (ids 34/4/0/15/83 flow, require=1 validated) with
        // shouldBindPBR=false/inWorld=false and curNormal=0 — correct for menu.
        // The open question is the VALUE AT DRAW TIME, so this now fires only
        // while rendering the world. KILLER: id==atlas + curNormal==atlas holder
        // = correct feed (look elsewhere); font/foreign id or flipping curNormal
        // = contamination (white-maze suspect); permanent 0 = holder path broken
        // (black suspect). Gate changed 2026-10-05: fire only once shouldBindPBR
        // is true (first 12), so the startup budget-burn can't repeat.
        if (shouldBindPBR && pbrProbeCount < 12) {
            Iris.logger.info("[PBRBIND] id={} shouldBindPBR={} inWorld={} curNormal={} curSpec={}", id,
                    shouldBindPBR, isRenderingWorld, currentNormalTexture, currentSpecularTexture);
            pbrProbeCount++;
        }
        if (shouldBindPBR && isRenderingWorld) {
            PBRTextureHolder pbrHolder = PBRTextureManager.INSTANCE.getOrLoadHolder(id);
              currentNormalTexture = pbrHolder.getNormalTexture().getGlTextureId();
              currentSpecularTexture = pbrHolder.getSpecularTexture().getGlTextureId();

            TextureFormat textureFormat = TextureFormatLoader.getFormat();
            if (textureFormat != null) {
                textureFormat.setupTextureParameters(PBRType.NORMAL, pbrHolder.getNormalTexture());
                textureFormat.setupTextureParameters(PBRType.SPECULAR, pbrHolder.getSpecularTexture());
            }

            PBRTextureManager.notifyPBRTexturesChanged();
        }
    }

    // ==================== IShaderPipeline implementation ====================

    @Override
    public void createShaders(RenderDevice device) {
        // Programs are already compiled during pipeline construction via the ProgramTable.
        // No additional shader creation needed here.
    }

    @Override
    public void begin(BlockRenderPass pass) {
        // Called by Relictium's ChunkRenderShaderBackend.begin(pass) instead of Sodium's default shader setup.
        // matchPass() selects the correct Iris Pass (FBO + program) based on the current rendering phase.
        matchPass();
    }

    @Override
    public void end(BlockRenderPass pass) {
        // Called by Relictium's ChunkRenderShaderBackend.end() instead of Sodium's default shader teardown.
        if (current != null) {
            current.stopUsing();
            current = null;
            Program.unbind();
        }
    }

    @Override
    public void delete() {
        // Relictium's ChunkRenderShaderBackend.delete() calls this when the chunk render backend is
        // torn down (renderGlobal.setWorldAndLoadRenderers during a shaderpack toggle / world reload).
        // The pipeline is still registered and active at that point; destroying it here would leave
        // every clear-pass framebuffer destroyed while the next frame still renders with this
        // pipeline ("Tried to use a destroyed GlResource" in prepareRenderTargets,
        // crash-2026-08-06_14.37.08). Only destroy when we are no longer the active pipeline; real
        // teardown happens in PipelineManager.destroyPipeline().
        if (ShaderPipelineManager.getActivePipeline() != this) {
            destroy();
        }
    }

    @Override
    public ChunkVertexType getVertexType() {
        return IrisModelVertexFormats.MODEL_VERTEX_XHFP;
    }

    @Override
    public boolean isReady() {
        return true;
    }

    // ==================== End IShaderPipeline implementation ====================

    private final class Pass {
        @Nullable
        private final Program program;
        private final GlFramebuffer framebufferBeforeTranslucents;
        private final GlFramebuffer framebufferAfterTranslucents;
        @Nullable
        private final AlphaTestOverride alphaTestOverride;
        @Nullable
        private final BlendModeOverride blendModeOverride;
        @Nullable
        private final List<BufferBlendOverride> bufferBlendOverrides;
        private final boolean shadowViewport;
        // TEMPORARY PROBE 2026-11-09: human-readable "<ProgramId><-<source file>" for [ENTPROBE].
        private String debugName = "(unnamed)";

        private Pass(@Nullable Program program, GlFramebuffer framebufferBeforeTranslucents, GlFramebuffer framebufferAfterTranslucents,
                     @Nullable AlphaTestOverride alphaTestOverride, @Nullable BlendModeOverride blendModeOverride, @Nullable List<BufferBlendOverride> bufferBlendOverrides, boolean shadowViewport) {
            this.program = program;
            this.framebufferBeforeTranslucents = framebufferBeforeTranslucents;
            this.framebufferAfterTranslucents = framebufferAfterTranslucents;
            this.alphaTestOverride = alphaTestOverride;
            this.blendModeOverride = blendModeOverride;
            this.bufferBlendOverrides = bufferBlendOverrides;
            this.shadowViewport = shadowViewport;
        }

        public void use() {
            if (isBeforeTranslucent) {
                framebufferBeforeTranslucents.bind();
            } else {
                framebufferAfterTranslucents.bind();
            }

            if (shadowViewport) {
                GlStateManager.viewport(0, 0, shadowMapResolution, shadowMapResolution);
            } else {
                Framebuffer main = Minecraft.getMinecraft().getFramebuffer();
                GlStateManager.viewport(0, 0, main.framebufferWidth, main.framebufferHeight);
            }

            // The sodium override program is bound by the chunk render backend
            // (MixinChunkRenderShaderBackend.iris$beginSodiumTerrain) when sodiumTerrainRendering
            // is true; binding the gbuffer program here would overwrite it with a program whose
            // fixed-function attribute locations do not match the XHFP chunk vertex format.
            if (!sodiumTerrainRendering && program != null) {
                program.use();
                customUniforms.push(this);
            }

            if (alphaTestOverride != null) {
                alphaTestOverride.apply();
            } else {
                // Previous program on the stack might have applied an override
                AlphaTestOverride.restore();
            }

            if (blendModeOverride != null) {
                blendModeOverride.apply();
            } else {
                // Previous program on the stack might have applied an override
                BlendModeOverride.restore();
            }

            if (bufferBlendOverrides != null && !bufferBlendOverrides.isEmpty()) {
                bufferBlendOverrides.forEach(BufferBlendOverride::apply);
            }
        }

        public void stopUsing() {
            if (alphaTestOverride != null) {
                AlphaTestOverride.restore();
            }

            if (blendModeOverride != null || (bufferBlendOverrides != null && !bufferBlendOverrides.isEmpty())) {
                BlendModeOverride.restore();
            }
        }

        @Nullable
        public Program getProgram() {
            return program;
        }

        public void destroy() {
            if (this.program != null) {
                this.program.destroy();
            }
        }
    }
}