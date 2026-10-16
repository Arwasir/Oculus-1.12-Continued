package net.coderbot.iris.mixin;

import net.coderbot.iris.Iris;
import net.coderbot.iris.compat.sodium.wrapper.math.Matrix4f;
import net.coderbot.iris.gl.program.Program;
import net.coderbot.iris.gbuffer_overrides.matching.InputAvailability;
import net.coderbot.iris.pipeline.PendingScreenOverlays;
import net.coderbot.iris.pipeline.WorldRenderingPhase;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.coderbot.iris.uniforms.SystemTimeUniforms;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.entity.Entity;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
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
public class MixinLevelRenderer {
    @Shadow
    public ItemRenderer itemRenderer;

    @Unique
    private boolean iris$wasShadowsActive;

    // Reused per-frame capture buffers for the gbuffer matrices (client render thread only).
    private static final FloatBuffer MODELVIEW_BUFFER = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer PROJECTION_BUFFER = BufferUtils.createFloatBuffer(16);

    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/RenderGlobal;renderSky(FI)V"),
            require = 0)
    private void iris$beginLevelRender(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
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

        // Shadow pass NOT IMPLEMENTED in the 1.12.2 port:
        // - ShadowRenderer.renderShadows expects a LevelRenderer; the port's net.minecraft.client.renderer.LevelRenderer
        //   stub only holds renderBuffers/frameId/clouds fields. getEntityRenderDispatcher() returns null, so
        //   dispatcher.shouldRender() in renderEntities/renderPlayerEntity NPEs when the pack requests entity shadows.
        // - levelRenderer.renderChunkLayer(...) and renderEntity(...) are no-ops: there is no sodium shadow terrain
        //   path in this port, so the shadow atlas would stay empty even if the call were made.
        // - Passing null here crashed at ShadowRenderer.java:467 (levelRenderer.getRenderBuffers()).
        // The vanilla pipeline (sky/terrain/entities/composite) does not depend on the shadow pass; shadow
        // uniforms simply keep their defaults. Re-enable once a real shadow terrain path exists.
        // (This hook used to be dead in the port because it targeted renderWorld; it is alive now that it targets
        // renderWorldPass — the crash #14 that surfaced on 08.04 was the first execution of this code path.)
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

    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/particle/ParticleManager;renderParticles(Lnet/minecraft/entity/Entity;F)V"),
            require = 0)
    private void iris$beginParticles(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.PARTICLES));
    }

    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/particle/ParticleManager;renderParticles(Lnet/minecraft/entity/Entity;F)V",
                    shift = At.Shift.AFTER), require = 0)
    private void iris$endParticles(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.NONE));
    }
}
