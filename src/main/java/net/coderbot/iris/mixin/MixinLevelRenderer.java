package net.coderbot.iris.mixin;

import net.coderbot.iris.Iris;
import net.coderbot.iris.compat.sodium.wrapper.math.Matrix4f;
import net.coderbot.iris.gl.program.Program;
import net.coderbot.iris.pipeline.WorldRenderingPhase;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.coderbot.iris.uniforms.SystemTimeUniforms;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.entity.Entity;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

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
    @Unique
    private boolean iris$wasShadowsActive;

    // TEMPORARY A/B flag (2026-09-05): TRUE = -R*C synthesis (true camera matrix for
    // every consumer — the only mismatch-free architecture: sodium clip, varyings,
    // readers, frustum and volumetrics all agree; matches upstream). FALSE = rotation-only
    // capture as in all builds before bak-20260905-1743. The 2112 A/B verdict in favor
    // of FALSE was confounded (pack switches + reloads in every test session, spider
    // bloom is reload-roulette, no controlled same-spot comparison) — re-testing TRUE
    // cleanly. Flip + rebuild to switch sides. Listed in docs/agent-handoff.md cleanup.
    @Unique
    private static final boolean IRIS_TRUE_CAMERA_CAPTURE = false;

    // Reused per-frame capture buffers for the gbuffer matrices (client render thread only).
    private static final FloatBuffer MODELVIEW_BUFFER = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer PROJECTION_BUFFER = BufferUtils.createFloatBuffer(16);

    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/RenderGlobal;renderSky(FI)V"),
            require = 1)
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
        iris$captureMatrices(partialTicks);

        Program.unbind();

        Iris.getPipelineManager().preparePipeline(Iris.getCurrentDimension());
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> {
            pipeline.beginLevelRendering();
        });
    }

    @Unique
    private static void iris$captureMatrices() {
        iris$captureMatrices(1.0F);
    }

    @Unique
    private static void iris$captureMatrices(float partialTicks) {
        MODELVIEW_BUFFER.clear();
        PROJECTION_BUFFER.clear();
        GlStateManager.getFloat(GL11.GL_MODELVIEW_MATRIX, MODELVIEW_BUFFER);
        GlStateManager.getFloat(GL11.GL_PROJECTION_MATRIX, PROJECTION_BUFFER);
        // 1.12.2 GL modelview carries NO camera translation (vanilla translates per-object;
        // verified 2026-09-05: live reads show bob-scale |t|~=1.6 vs |cam|~=220). But the
        // patched sodium shaders need a TRUE camera view matrix: line 454 does
        // gl_Position = proj * gbufferModelView * position with player-space position,
        // which is only correct when V*C == 0, i.e. translation == -R*C. Relictium's own
        // vanilla path gets this from ActiveRenderInfo, never from the GL stack.
        // Synthesize it here so EVERY consumer (terrain override, matrix uniforms, sky,
        // frustum culler) sees one true camera matrix, matching upstream Iris. Rotation
        // (incl. bob/hurt) stays exactly as vanilla rendered it; only translation is set.
        // Buffer semantics: native GL writes do not advance position, absolute puts below
        // don't move it either, so fromFloatBuffer reads [0..16) correctly (no flip!).
        // See IRIS_TRUE_CAMERA_CAPTURE: false restores pre-1743 rotation-only capture.
        if (!IRIS_TRUE_CAMERA_CAPTURE) {
            CapturedRenderingState.INSTANCE.setGbufferModelView(Matrix4f.fromFloatBuffer(MODELVIEW_BUFFER));
            CapturedRenderingState.INSTANCE.setGbufferProjection(Matrix4f.fromFloatBuffer(PROJECTION_BUFFER));
            return;
        }
        try {
            Entity viewEntity = Minecraft.getMinecraft().getRenderViewEntity();
            if (viewEntity != null) {
                net.minecraft.util.math.Vec3d eye = viewEntity.getPositionEyes(partialTicks);
                float cx = (float) eye.x;
                float cy = (float) eye.y;
                float cz = (float) eye.z;
                float r00 = MODELVIEW_BUFFER.get(0);
                float r01 = MODELVIEW_BUFFER.get(1);
                float r02 = MODELVIEW_BUFFER.get(2);
                float r10 = MODELVIEW_BUFFER.get(4);
                float r11 = MODELVIEW_BUFFER.get(5);
                float r12 = MODELVIEW_BUFFER.get(6);
                float r20 = MODELVIEW_BUFFER.get(8);
                float r21 = MODELVIEW_BUFFER.get(9);
                float r22 = MODELVIEW_BUFFER.get(10);
                MODELVIEW_BUFFER.put(12, -(r00 * cx + r10 * cy + r20 * cz));
                MODELVIEW_BUFFER.put(13, -(r01 * cx + r11 * cy + r21 * cz));
                MODELVIEW_BUFFER.put(14, -(r02 * cx + r12 * cy + r22 * cz));
            }
        } catch (Throwable t) {
            // Capture must never throw (would break beginLevelRender); keep GL-read values.
            net.coderbot.iris.Probe.log("MVCAPFAIL", "translation synthesis failed: " + t);
        }
        CapturedRenderingState.INSTANCE.setGbufferModelView(Matrix4f.fromFloatBuffer(MODELVIEW_BUFFER));
        CapturedRenderingState.INSTANCE.setGbufferProjection(Matrix4f.fromFloatBuffer(PROJECTION_BUFFER));
    }

    @Unique
    private static void iris$captureProjectionOnly() {
        PROJECTION_BUFFER.clear();
        GlStateManager.getFloat(GL11.GL_PROJECTION_MATRIX, PROJECTION_BUFFER);
        CapturedRenderingState.INSTANCE.setGbufferProjection(Matrix4f.fromFloatBuffer(PROJECTION_BUFFER));
    }

    @Inject(method = "renderWorld", at = @At("RETURN"), require = 0)
    private void iris$endLevelRender(float partialTicks, long finishTimeNano, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> {
            Minecraft.getMinecraft().profiler.endStartSection("iris_final");
            pipeline.finalizeLevelRendering();
        });
        Program.unbind();
    }

    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/RenderGlobal;setupTerrain(Lnet/minecraft/entity/Entity;DLnet/minecraft/client/renderer/culling/ICamera;IZ)V"),
            require = 1)
    private void iris$renderTerrainShadows(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        // 1.12.2 port: re-capture the gbuffer model-view and projection matrices from the fixed-function
        // GL matrix stack. In 1.16 these are captured by MixinLevelRenderer (matrices.last().pose())
        // and MixinGameRenderer (projectionMatrix); 1.12.2 has no MatrixStack, so the matrices live on
        // the GL stack, set up by EntityRenderer.setupCameraTransform (renderWorldPass:1329) and the
        // post-sky projection restore (renderWorldPass:1350-1352, far = farPlaneDistance * sqrt(2)).
        // The primary capture now happens in iris$beginLevelRender (before the horizon/sky draws, with
        // the sky-extended projection far*2.0); this hook re-captures with the restored projection so
        // gbufferProjection matches the terrain pass (renderBlockLayer at 1381).
        // 1.12.2 port fix: re-capture ONLY the projection here. The model-view matrix must
        // stay the camera transform captured in iris$beginLevelRender (right after
        // setupCameraTransform). Re-capturing the model-view at setupTerrain would pick up the
        // sky matrix (renderSky does not restore GL_MODELVIEW) or the per-chunk matrix that
        // Relictium installs during chunk drawing, which makes gbufferModelView the per-chunk
        // matrix instead of the camera matrix and double-translates terrain onto the camera.
        // gbufferProjection must still be refreshed because the sky pass extends the far plane
        // (far*2.0) and it is restored (far*SQRT_2) before terrain.
        iris$captureProjectionOnly();

        // 1.12.2 shadow pass (Phase A): render entities + block entities into the shadow depth
        // map from the light's point of view, BEFORE the main terrain pass samples it. The upstream
        // ShadowRenderer.renderShadows(LevelRenderer) signature does not exist in this port; our
        // ported overload takes ActiveRenderInfo and drives RenderManager / TileEntityRendererDispatcher
        // directly, so the old "LevelRenderer stub NPE" objection no longer applies. Terrain shadows
        // (Phase B) are still unimplemented — without terrain depth in the map, only entity/block-entity
        // shadows will appear, and packs that rely on terrain self-shadowing may show limited effect.
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> pipeline.renderShadows(null));
    }

    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/RenderGlobal;renderSky(FI)V"),
            require = 0)
    private void iris$beginSky(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.CUSTOM_SKY));
    }

    @Inject(method = "renderWorldPass",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/RenderGlobal;renderSky(FI)V", shift = At.Shift.AFTER),
            require = 0)
    private void iris$endSky(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline ->
                pipeline.setPhase(WorldRenderingPhase.NONE));
    }

    @Inject(method = "renderCloudsCheck",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/RenderGlobal;renderClouds(FIDDD)V"),
            require = 1)
    private void iris$beginClouds(RenderGlobal renderGlobalIn, float partialTicks, int pass, double x, double y, double z, CallbackInfo ci) {
        // The sky pass extends the projection far plane (renderWorldPass:1347, far*2.0) and restores
        // it (renderWorldPass:1352, far*SQRT_2) before the clouds; re-capture so gbufferProjection
        // matches the projection the clouds are actually drawn with.
        // NOTE (2026-09-05): modelview re-capture here is SAFE — verified via mc-source that
        // RenderGlobal.renderSky is push/pop-balanced (4/4) and never leaves GL_PROJECTION, so the
        // GL modelview at this point is still the camera transform from setupCameraTransform.
        // A prior theory blaming sky-rotated leftovers is DEAD; do not "fix" this to
        // projection-only without new evidence.
        iris$captureMatrices(partialTicks);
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
