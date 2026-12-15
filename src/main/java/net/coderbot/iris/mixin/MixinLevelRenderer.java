package net.coderbot.iris.mixin;

import net.coderbot.iris.Iris;
import net.coderbot.iris.compat.sodium.wrapper.math.Matrix4f;
import net.coderbot.iris.debug.GlErrorProbe;
import net.coderbot.iris.fantastic.ParticleRenderingPhase;
import net.coderbot.iris.fantastic.PhasedParticleManager;
import net.coderbot.iris.gl.program.Program;
import net.coderbot.iris.gbuffer_overrides.matching.InputAvailability;
import net.coderbot.iris.pipeline.PendingScreenOverlays;
import net.coderbot.iris.pipeline.ShadowRenderer;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.coderbot.iris.pipeline.WorldRenderingPhase;
import net.coderbot.iris.shaderpack.ParticleRenderingSettings;
import net.coderbot.iris.shadows.RenderGlobalLevelRenderer;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.coderbot.iris.uniforms.SystemTimeUniforms;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.entity.Entity;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.lwjgl.util.glu.Project;

import java.nio.FloatBuffer;

/**
 * 1.12.2 port note:
 * In 1.16.5 these hooks target WorldRenderer.renderLevel, which contains all the world rendering.
 * In 1.12.2 EntityRenderer.renderWorld is only a thin wrapper that calls renderWorldPass(int, float, long);
 * sky, terrain, entities, clouds, particles and the world border are all rendered inside renderWorldPass.
 * The previous renderWorld-targeted INVOKE injections were dead (require=0, silent), so the pipeline
 * never began: isRenderingWorld stayed false and matchPass() returned null every frame. The deferred
 * framebuffer was never bound and the composite never ran, which made the world render as if every
 * terrain fragment had been discarded (sky + entities visible, terrain invisible).
 */
@Mixin(EntityRenderer.class)
public abstract class MixinLevelRenderer {
    @Shadow
    public ItemRenderer itemRenderer;

    @Shadow
    public abstract void enableLightmap();

    @Shadow
    public abstract void disableLightmap();

    // 1.12.2: private target methods cannot be declared abstract in Java; same stub pattern as
    // LevelRendererMixin in the 1.12.2 Oculus fork — Mixin discards the body.
    @Shadow
    private void setupFog(int startCoords, float partialTicks) {
    }

    @Unique
    private boolean iris$wasShadowsActive;

    @Unique
    private boolean iris$pendingLateParticles;

    @Unique
    private boolean iris$pendingLateLitParticles;

    /**
     * Persistent shadow-pass adapter and probe timer (client render thread only). The adapter is
     * re-created only when Minecraft.renderGlobal changes (world load/unload): it carries the
     * chunk-setup frame counter consumed by SodiumWorldRenderer.updateChunks for its culling-graph
     * refresh cadence (hasForcedFrustum = frame == renderDistanceChunks), which must keep
     * advancing across frames.
     */
    @Unique
    private RenderGlobalLevelRenderer iris$shadowLevelRenderer;

    @Unique
    private static long iris$lastShadowLog;

    // TEMPORARY [SHADOW-ENTITY-CTX]: one global window, not per entity/program.
    // Remove after cold-entry XP-orb and tile-entity lifecycle validation.
    @Unique
    private static long iris$lastShadowContextLog;

    @Unique
    private static int iris$depthKeepLogCounter;

    // Reused per-frame capture buffers for the gbuffer matrices (client render thread only).
    private static final FloatBuffer MODELVIEW_BUFFER = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer PROJECTION_BUFFER = BufferUtils.createFloatBuffer(16);

    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/RenderGlobal;renderSky(FI)V"),
            require = 0)
    private void iris$beginLevelRender(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        // TEMPORARY probe: first boundary after the shadow pass and setupTerrain.
        GlErrorProbe.check("pre-main");
        CapturedRenderingState.INSTANCE.setTickDelta(partialTicks);
        SystemTimeUniforms.COUNTER.beginFrame();
        SystemTimeUniforms.TIMER.beginFrame(finishTimeNano);

        // Capture the gbuffer matrices BEFORE beginLevelRendering: the horizon box is drawn inside
        // beginLevelRendering (HorizonRenderer.renderHorizon -> VertexBuffer.drawArrays ->
        // GlStateManager.glDrawArrays), which triggers iris$beforeDrawArrays -> syncProgram ->
        // Pass.use -> uniform update. Without a capture here, CapturedRenderingState holds null
        // matrices on the first frame and MatrixUniforms$Inverted NPEs (crash 02:31, 08.10).
        // setupCameraTransform (renderWorldPass:1329) has already run, so the GL stack holds the
        // camera transform; the projection is the sky-extended one (far*2.0, renderWorldPass:1347),
        // which is exactly what the sky draws use. iris$beginClouds and iris$renderTerrainShadows
        // re-capture after the projection restore (far*SQRT_2) for the clouds and the terrain.
        iris$captureMatrices();

        Program.unbind();

        Iris.getPipelineManager().preparePipeline(Iris.getCurrentDimension());
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> pipeline.beginLevelRendering());
    }

    @Unique
    private static void iris$captureMatrices() {
        MODELVIEW_BUFFER.clear();
        PROJECTION_BUFFER.clear();
        GlStateManager.getFloat(GL11.GL_MODELVIEW_MATRIX, MODELVIEW_BUFFER);
        GlStateManager.getFloat(GL11.GL_PROJECTION_MATRIX, PROJECTION_BUFFER);
        CapturedRenderingState.INSTANCE.setGbufferModelView(Matrix4f.fromFloatBuffer(MODELVIEW_BUFFER));
        CapturedRenderingState.INSTANCE.setGbufferProjection(Matrix4f.fromFloatBuffer(PROJECTION_BUFFER));
    }

    @Inject(method = "renderWorld", at = @At("RETURN"), require = 0)
    private void iris$endLevelRender(float partialTicks, long finishTimeNano, CallbackInfo ci) {
        // TEMPORARY probe: end of the world pass — everything except the GUI has run.
        GlErrorProbe.check("post-world");
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> {
            Minecraft.getMinecraft().profiler.endStartSection("iris_final");
            pipeline.finalizeLevelRendering();
        });
        Program.unbind();

        // Deferred overlays (see MixinScreenEffectRenderer): the mid-hand call was
        // cancelled because our gbuffer was bound; re-run now that finalize put the
        // composite output into the vanilla main framebuffer. Context replicates the
        // vanilla overlay site (EntityRenderer.renderHand: perspective 0.05 x far*2,
        // camera modelview without bobbing/hurt tilt — vanilla pops those before
        // overlays). Depth is cleared: the overlay quads are NDC and must not test
        // against composite leftovers. Fire leaves depthFunc(ALWAYS); restore LEQUAL
        // so GUI depth behaves (matches the R1 reload baseline).
        // beginReplay/endReplay: without the flag, the renderOverlays call below would
        // re-defer itself via MixinScreenEffectRenderer every frame (pendingOverlays set
        // again during the replay), so the replay would never stop.
        if (PendingScreenOverlays.take()) {
            Minecraft mc = Minecraft.getMinecraft();
            mc.getFramebuffer().bindFramebuffer(false);
            GlStateManager.viewport(0, 0, mc.displayWidth, mc.displayHeight);
            GlStateManager.matrixMode(5889);
            GlStateManager.loadIdentity();
            Project.gluPerspective(mc.gameSettings.fovSetting,
                    (float) mc.displayWidth / (float) mc.displayHeight, 0.05F,
                    (float) (mc.gameSettings.renderDistanceChunks * 16) * 2.0F);
            GlStateManager.matrixMode(5888);
            GlStateManager.loadIdentity();
            GlStateManager.depthMask(true);
            GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);
            PendingScreenOverlays.beginReplay();
            try {
                this.itemRenderer.renderOverlays(partialTicks);
            } finally {
                PendingScreenOverlays.endReplay();
            }
            GlStateManager.depthFunc(GL11.GL_LEQUAL);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/RenderGlobal;setupTerrain(Lnet/minecraft/entity/Entity;DLnet/minecraft/client/renderer/culling/ICamera;IZ)V"),
            require = 0)
    private void iris$renderTerrainShadows(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        // 1.12.2 port: re-capture the gbuffer model-view and projection matrices from the fixed-function
        // GL matrix stack. In 1.16 these are captured by MixinLevelRenderer (matrices.last().pose())
        // and MixinGameRenderer (projectionMatrix); 1.12.2 has no MatrixStack, so the matrices live on
        // the GL stack, set up by EntityRenderer.setupCameraTransform (renderWorldPass:1329) and the
        // post-sky projection restore (renderWorldPass:1350-1352, far = farPlaneDistance * sqrt(2)).
        // The primary capture now happens in iris$beginLevelRender (before the horizon/sky draws, with
        // the sky-extended projection far*2.0); this hook re-captures with the restored projection so
        // gbufferProjection matches the terrain pass (renderBlockLayer at 1381).
        iris$captureMatrices();

        // The shadow pass runs here, before the vanilla setupTerrain below. The terrain setup for
        // the shadow camera (RenderGlobal.setupTerrain -> Relictium -> SodiumWorldRenderer.updateChunks
        // with the shadow frustum) happens inside renderShadows() itself, and entities / block
        // entities are drawn with the shadow model-view loaded by ShadowRenderer.setupGlState.
        // All output goes into the shadow framebuffer. prepareRenderTargets() only clears the shadow
        // targets and ends by binding the vanilla framebuffer; the shadow FBO and viewport are bound
        // per-pass by Pass.use() (matchPass -> getCondition returns SHADOW while isRenderingShadow
        // is active).
        //
        // Anaglyph renders the world twice (renderWorldPass(0) and (1), EntityRenderer:1304-1307);
        // the normal path is a single renderWorldPass(2) (EntityRenderer:1312). The shadow map does
        // not depend on the eye offset, so generate it once per frame, on the first pass.
        if (pass == 1) {
            return;
        }

        Minecraft mc = Minecraft.getMinecraft();

        if (mc.world == null || mc.renderGlobal == null) {
            return;
        }

        Entity cameraEntity = mc.getRenderViewEntity();

        if (cameraEntity == null) {
            return;
        }

        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipeline().orElse(null);

        if (pipeline == null) {
            return;
        }

        if (iris$shadowLevelRenderer == null || iris$shadowLevelRenderer.getRenderGlobal() != mc.renderGlobal) {
            // Re-created only on world change; see the field comment for why it must persist.
            iris$shadowLevelRenderer = new RenderGlobalLevelRenderer(mc.renderGlobal);
        }

        iris$shadowLevelRenderer.setCamera(cameraEntity, partialTicks);

        // This hook precedes RenderGlobal.renderEntities, which normally prepares both
        // dispatchers before drawing anything. Updating the draw origin alone is insufficient:
        // RenderXPOrb reads RenderManager.options (null on a fresh manager until preparation),
        // and tile-entity renderers also need the current world/camera/texture context.
        // Use the same player-camera context as vanilla; the shadow matrices are installed
        // separately by ShadowRenderer. These are current-frame inputs, not temporary light-
        // camera overrides, so the subsequent vanilla preparation can repeat them unchanged.
        RenderManager renderManager = iris$shadowLevelRenderer.getEntityRenderDispatcher();
        long contextNow = System.currentTimeMillis();
        boolean logContext = contextNow - iris$lastShadowContextLog >= 5000L;
        if (logContext) {
            iris$lastShadowContextLog = contextNow;
            // TEMPORARY: null options before preparation supports the cold-entry crash
            // mechanism; non-null at a reproduced failing draw would refute that mechanism.
            Iris.logger.info("[SHADOW-ENTITY-CTX] before options={} worldCurrent={} cameraCurrent={}",
                    renderManager.options != null, renderManager.world == mc.world,
                    renderManager.renderViewEntity == cameraEntity);
        }

        TileEntityRendererDispatcher.instance.prepare(mc.world, mc.getTextureManager(),
                mc.fontRenderer, cameraEntity, mc.objectMouseOver, partialTicks);
        renderManager.cacheActiveRenderInfo(mc.world, mc.fontRenderer, cameraEntity,
                mc.pointedEntity, mc.gameSettings, partialTicks);

        if (logContext) {
            Iris.logger.info("[SHADOW-ENTITY-CTX] prepared optionsCurrent={} worldCurrent={}"
                            + " cameraCurrent={} viewYaw={} viewPitch={}",
                    renderManager.options == mc.gameSettings, renderManager.world == mc.world,
                    renderManager.renderViewEntity == cameraEntity,
                    renderManager.playerViewY, renderManager.playerViewX);
        }

        // Vanilla refreshes the entity / block-entity draw origin only in
        // RenderGlobal.renderEntities (RenderGlobal:598-604), which runs after this hook. Without
        // this, the shadow pass would place entities and block entities using the previous frame's
        // origin while the sodium terrain uses this frame's (Relictium derives its chunk offsets
        // from the entity passed to renderBlockLayer) — their shadows would lag the world during
        // movement. Same entity and expression as RenderGlobal.renderEntities:598-601.
        double shadowOriginX = cameraEntity.lastTickPosX + (cameraEntity.posX - cameraEntity.lastTickPosX) * (double) partialTicks;
        double shadowOriginY = cameraEntity.lastTickPosY + (cameraEntity.posY - cameraEntity.lastTickPosY) * (double) partialTicks;
        double shadowOriginZ = cameraEntity.lastTickPosZ + (cameraEntity.posZ - cameraEntity.lastTickPosZ) * (double) partialTicks;

        TileEntityRendererDispatcher.staticPlayerX = shadowOriginX;
        TileEntityRendererDispatcher.staticPlayerY = shadowOriginY;
        TileEntityRendererDispatcher.staticPlayerZ = shadowOriginZ;
        renderManager.setRenderPosition(shadowOriginX, shadowOriginY, shadowOriginZ);

        pipeline.renderShadows(iris$shadowLevelRenderer, null);

        // TEMPORARY probe (remove after in-client validation of the shadow pass; cleanup entry in
        // docs/agent-handoff.md). "[SHADOW] pass done" proves this hook runs with a live pipeline;
        // be=never-entered means renderShadows() returned at its shadow-distance-0 early return
        // (pack/user disabled the pass; F3 then shows "Shadow distance 0"), a number means the pass
        // rendered that many block entities from visibleBlockEntities. err is the GL error state
        // right after the pass (consumed here; the main-pass probes read errors later). One line
        // per 5 s.
        long now = System.currentTimeMillis();
        if (now - iris$lastShadowLog >= 5000L) {
            iris$lastShadowLog = now;
            Iris.logger.info("[SHADOW] pass done: be="
                    + (ShadowRenderer.visibleBlockEntities == null ? "never-entered" : ShadowRenderer.visibleBlockEntities.size())
                    + " err=" + GL11.glGetError());
        }
    }

    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/RenderGlobal;renderSky(FI)V"),
            require = 0)
    private void iris$beginSky(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        // 2026-10-13 (#task1): the whole renderSky span is untextured geometry
        // (background POSITION box, sunrise/sunset POSITION_COLOR fan, stars)
        // EXCEPT the sun/moon POSITION_TEX quads (flagged explicitly in
        // MixinRenderGlobal_SunMoonToggle). The texture flag sticks at true all
        // frame (the disable hook never clears by design), so without this the
        // background binds SkyTextured and the pack discards it — no disk, no
        // procedural stars. Force the untextured variant for the span.
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> {
            pipeline.setInputs(new InputAvailability(false, false, false));
            pipeline.setPhase(WorldRenderingPhase.CUSTOM_SKY);
        });
    }

    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/RenderGlobal;renderSky(FI)V", shift = At.Shift.AFTER),
            require = 0)
    private void iris$endSky(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        // TEMPORARY probe: sky pass boundary.
        GlErrorProbe.check("post-sky");
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> {
            // Restore the textured baseline for terrain (matches the
            // destroyEverything post-reload baseline; terrain re-enables
            // textures itself anyway, this just keeps it deterministic).
            pipeline.setInputs(new InputAvailability(true, true, false));
            pipeline.setPhase(WorldRenderingPhase.NONE);
        });
    }

    @Inject(method = "renderCloudsCheck",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/RenderGlobal;renderClouds(FIDDD)V"),
            require = 0)
    private void iris$beginClouds(RenderGlobal renderGlobalIn, float partialTicks, int pass, double x, double y, double z, CallbackInfo ci) {
        // The sky pass extends the projection far plane (renderWorldPass:1347, far*2.0) and restores
        // it (renderWorldPass:1352, far*SQRT_2) before the clouds; re-capture so gbufferProjection
        // matches the projection the clouds are actually drawn with.
        iris$captureMatrices();
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.CLOUDS));
    }

    @Inject(method = "renderCloudsCheck",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/RenderGlobal;renderClouds(FIDDD)V", shift = At.Shift.AFTER),
            require = 0)
    private void iris$endClouds(RenderGlobal renderGlobalIn, float partialTicks, int pass, double x, double y, double z, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.NONE));
    }

    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/RenderGlobal;renderBlockLayer(Lnet/minecraft/util/BlockRenderLayer;DILnet/minecraft/entity/Entity;)I"),
            require = 0)
    private void iris$beginTerrainLayer(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        // Phase is now set per-layer in MixinRenderGlobal via renderBlockLayer hook
    }

    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/RenderGlobal;renderBlockLayer(Lnet/minecraft/util/BlockRenderLayer;DILnet/minecraft/entity/Entity;)I",
                    shift = At.Shift.AFTER), require = 0)
    private void iris$endTerrainLayer(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        // Phase is now reset per-layer in MixinRenderGlobal via renderBlockLayer hook
        // TEMPORARY probe: fires after each renderBlockLayer call (solid, cutout_mipped, cutout, translucent).
        GlErrorProbe.check("post-terrain-layer");
    }

    @Inject(method = "renderRainSnow", at = @At("HEAD"), require = 0)
    private void iris$beginWeather(float partialTicks, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.RAIN_SNOW));
    }

    @Inject(method = "renderRainSnow", at = @At("RETURN"), require = 0)
    private void iris$endWeather(float partialTicks, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.NONE));
    }

    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/RenderGlobal;renderWorldBorder(Lnet/minecraft/entity/Entity;F)V"),
            require = 0)
    private void iris$beginWorldBorder(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.WORLD_BORDER));
    }

    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/RenderGlobal;renderWorldBorder(Lnet/minecraft/entity/Entity;F)V",
                    shift = At.Shift.AFTER), require = 0)
    private void iris$endWorldBorder(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.NONE));
    }

    @Unique
    private static ParticleRenderingSettings iris$getParticleRenderingSettings() {
        return Iris.getPipelineManager().getPipeline()
                .map(WorldRenderingPipeline::getParticleRenderingSettings)
                .orElse(ParticleRenderingSettings.MIXED);
    }

    @Inject(method = "renderWorldPass", at = @At("HEAD"), require = 1)
    private void iris$resetParticleOrderingState(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        this.iris$pendingLateParticles = false;
        this.iris$pendingLateLitParticles = false;
    }

    /**
     * 1.12.2 vanilla renders particles once, after opaque terrain/entities and BEFORE weather, the
     * world border and translucent terrain ({@code EntityRenderer.renderWorldPass}:1436-1440 vs
     * :1460). The deferred programs run in {@code beginTranslucents()} at the HEAD of the
     * translucent terrain layer, so the vanilla particle site is already "before deferred".
     *
     * <p>Phases: BEFORE keeps all particles at the vanilla site; AFTER defers them to
     * {@link #iris$renderParticlesAfterTranslucents}; MIXED renders only opaque particles here and
     * defers the translucent ones. Lit particles (layer 3, {@code renderLitParticles}) follow the
     * same BEFORE/MIXED-early, AFTER-late placement.</p>
     */
    @Redirect(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/particle/ParticleManager;renderParticles(Lnet/minecraft/entity/Entity;F)V"),
            require = 1)
    private void iris$renderParticlesEarly(ParticleManager particleManager, Entity entityIn, float partialTicks) {
        // TEMPORARY probe: after the three opaque terrain layers and renderEntities, before particles.
        GlErrorProbe.check("post-entities");

        ParticleRenderingSettings settings = iris$getParticleRenderingSettings();

        if (settings == ParticleRenderingSettings.AFTER) {
            this.iris$pendingLateParticles = true;
            return;
        }

        PhasedParticleManager phased = particleManager instanceof PhasedParticleManager
                ? (PhasedParticleManager) particleManager : null;

        if (settings == ParticleRenderingSettings.MIXED) {
            if (phased != null) {
                phased.setParticleRenderingPhase(ParticleRenderingPhase.OPAQUE);
                this.iris$pendingLateParticles = true;
            }
            // If the phase mixin is unavailable, render everything once here instead of twice.
        } else if (phased != null) {
            phased.setParticleRenderingPhase(ParticleRenderingPhase.EVERYTHING);
        }

        try {
            particleManager.renderParticles(entityIn, partialTicks);
        } finally {
            if (phased != null) {
                phased.setParticleRenderingPhase(ParticleRenderingPhase.EVERYTHING);
            }
        }

        // TEMPORARY probe: after sky + terrain layers + entities + particles.
        GlErrorProbe.check("post-particles");
    }

    @Redirect(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/particle/ParticleManager;renderLitParticles(Lnet/minecraft/entity/Entity;F)V"),
            require = 1)
    private void iris$renderLitParticlesEarly(ParticleManager particleManager, Entity entityIn, float partialTicks) {
        if (iris$getParticleRenderingSettings() == ParticleRenderingSettings.AFTER) {
            this.iris$pendingLateLitParticles = true;
            return;
        }

        // BEFORE and MIXED keep lit particles at the vanilla pre-translucent site.
        particleManager.renderLitParticles(entityIn, partialTicks);
    }

    /**
     * Relocated particle pass for AFTER/MIXED. Runs right after vanilla resets its state following
     * translucent terrain and the pass-1 entity render (after {@code GlStateManager.disableFog()},
     * renderWorldPass:1476), before above-cloud clouds and forge render-last. Re-establishes the
     * lightmap and fog state of the vanilla particle site (:1434-1441).
     */
    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/GlStateManager;disableFog()V",
                    shift = At.Shift.AFTER),
            require = 1)
    private void iris$renderParticlesAfterTranslucents(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        boolean renderLit = this.iris$pendingLateLitParticles;
        boolean renderParticles = this.iris$pendingLateParticles;
        this.iris$pendingLateLitParticles = false;
        this.iris$pendingLateParticles = false;

        if (!renderLit && !renderParticles) {
            return;
        }

        Minecraft mc = Minecraft.getMinecraft();
        Entity entity = mc.getRenderViewEntity();
        ParticleManager particleManager = mc.effectRenderer;

        if (entity == null || particleManager == null) {
            return;
        }

        ParticleRenderingSettings settings = iris$getParticleRenderingSettings();
        PhasedParticleManager phased = particleManager instanceof PhasedParticleManager
                ? (PhasedParticleManager) particleManager : null;

        this.enableLightmap();
        RenderHelper.disableStandardItemLighting();
        this.setupFog(0, partialTicks);

        try {
            if (renderLit) {
                particleManager.renderLitParticles(entity, partialTicks);
            }

            if (renderParticles) {
                if (settings == ParticleRenderingSettings.MIXED && phased != null) {
                    phased.setParticleRenderingPhase(ParticleRenderingPhase.TRANSLUCENT);
                } else if (phased != null) {
                    phased.setParticleRenderingPhase(ParticleRenderingPhase.EVERYTHING);
                }

                try {
                    particleManager.renderParticles(entity, partialTicks);
                } finally {
                    if (phased != null) {
                        phased.setParticleRenderingPhase(ParticleRenderingPhase.EVERYTHING);
                    }
                }
            }
        } finally {
            GlStateManager.disableFog();
            this.disableLightmap();
        }

        // TEMPORARY probe: after the deferred/split particle pass.
        GlErrorProbe.check("post-particles");
    }

    /**
     * 2026-11-03 — depthtex0 / depthtex2 preservation across vanilla's pre-hand depth clear.
     *
     * <p>Vanilla clears the depth buffer immediately before the first-person hand
     * ({@code EntityRenderer.renderWorldPass:1491}, {@code GlStateManager.clear(256)}), and the
     * port's gbuffer framebuffer is still bound at that point, so that clear erases the world
     * depth owned by {@code RenderTargets.mainDepth}. Two measured consequences
     * ({@code [DEPTH]} probe):</p>
     *
     * <ul>
     *   <li>{@code depthtex0} at composite time contained only the hand's depth — the world depth
     *       at screen centre and ground was 1.0. {@code composite.glsl:93-96} reconstructs
     *       {@code viewPos} from {@code z0} with {@code gbufferProjectionInverse}, but the hand is
     *       drawn with {@code renderHand}'s own projection (near 0.05, far * 2), so the
     *       reconstructed distance at hand pixels is meaningless and every distance-based effect
     *       (fog, volumetrics, DOF) hits the hand wrongly.</li>
     *   <li>{@code beginHand()} runs at HEAD of {@code renderItemInFirstPerson}, i.e. after the
     *       clear, so {@code copyPreHandDepth()} copied the already-cleared buffer and
     *       {@code depthtex2} was empty instead of "world depth without the hand".</li>
     * </ul>
     *
     * <p>Iris 1.16+ has correct depth here by construction: it draws the hand inside the world
     * pass, so the hand writes into the world depth buffer. On 1.12.2 the equivalent is to keep
     * the world depth in our own FBO and let the hand draw over it. The hand still depth-tests
     * against the world, so geometry closer than the hand (~0.5 m) can clip it — the same
     * behaviour as Iris. The vanilla framebuffer's depth buffer is not sampled by anything while
     * a pack is active, so leaving it uncleared is harmless.</p>
     *
     * <p>{@code ordinal = 1} picks the second {@code clear} in {@code renderWorldPass}
     * ({@code renderWorldPass:1491}); the first one ({@code :1327}, colour+depth) runs before
     * {@code beginLevelRendering} binds our targets and must stay untouched. The mask check is a
     * second guard: only a depth-only clear is suppressed.</p>
     */
    @Redirect(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/GlStateManager;clear(I)V", ordinal = 1),
            require = 1)
    private void iris$keepWorldDepthBeforeHand(int mask) {
        if (mask == GL11.GL_DEPTH_BUFFER_BIT && Iris.getPipelineManager().getPipeline()
                .map(WorldRenderingPipeline::isLevelRendering).orElse(false)) {
            if (iris$depthKeepLogCounter++ % 600 == 0) {
                Iris.logger.info("[DEPTHKEEP] suppressed pre-hand depth clear mask={} drawFbo={} readFbo={}",
                        mask,
                        GlStateManager.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING),
                        GlStateManager.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING));
            }

            return;
        }

        GlStateManager.clear(mask);
    }
}
