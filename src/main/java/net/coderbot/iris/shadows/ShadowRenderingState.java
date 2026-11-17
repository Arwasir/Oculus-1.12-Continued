package net.coderbot.iris.shadows;

import net.coderbot.iris.compat.sodium.wrapper.math.Matrix4f;
import net.coderbot.iris.pipeline.ShadowRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;

/**
 * Global state for the shadow rendering pass.  During the shadow pass, the renderer
 * calls {@link #beginEntityFiltering} with the shader-pack's entity/block-entity
 * visibility flags, then renders entities through the vanilla path.  Mixins on
 * {@code RenderManager} and {@code TileEntityRendererDispatcher} check
 * {@link #shouldRenderEntity}/{@link #shouldRenderBlockEntities} to skip entities
 * that the pack doesn't want in the shadow map.
 *
 * <p>Restored 2026-09-27 (R2): callers are {@code MixinRenderManager} (top-level)
 * and {@code MixinTileEntityRendererDispatcher}, plus the
 * {@code beginEntityFiltering} publish/reset calls in
 * {@code ShadowRenderer.renderShadows}.</p>
 *
 * <p>The fork (net.oculus) gates <b>every</b> downstream mixin on
 * {@link #areShadowsCurrentlyBeingRendered()}; this port replicates the same gating
 * by delegating to {@link ShadowRenderer#ACTIVE}.</p>
 *
 * <p>Restored 2026-09-25: an uncommitted workdir edit had stripped the whole
 * entity-filtering block below, breaking the committed callers
 * (MixinRenderManager, MixinTileEntityRendererDispatcher) and the build.
 * This is the HEAD content; do not strip again.</p>
 */
public class ShadowRenderingState {
    // --- Shadow pass active flag (delegates to ShadowRenderer.ACTIVE) ---

    public static boolean areShadowsCurrentlyBeingRendered() {
        return ShadowRenderer.ACTIVE;
    }

    /**
     * The shadow pass view-projection (P * S) that the sodium chunk programs must receive as
     * {@code u_ModelViewProjectionMatrix}.
     *
     * <p>Verified 2026-10-17 against the patched sources dumped to
     * {@code patched_shaders/104_shadow.vsh} and {@code 107_shadow_sodium.vsh}: the pack builds
     * {@code position = shadowModelViewInverse * shadowProjectionInverse * ftransform();} followed
     * by {@code gl_Position = shadowProjection * shadowModelView * position;}. The sodium variant
     * replaces ftransform() with iris_ftransform(), which is
     * {@code u_ModelViewProjectionMatrix * vec4((iris_Pos * u_ModelScale) + iris_ModelOffset.xyz, 1.0)}.
     * Both wrapping products cancel, so the whole chain collapses to exactly
     * {@code u_ModelViewProjectionMatrix * vertex} — the uniform must contain the full shadow
     * view-projection, not the projection alone. Replaces the former {@code getShadowOrthoMatrix()}
     * (which returned P only and would have projected sodium shadow chunks without the light-space
     * model-view; it had no other callers). The fork agrees: oculus-1.12.2
     * OculusRelictiumChunkProgram.uploadIrisMatrices uploads P * MV.</p>
     */
    public static Matrix4f getShadowModelViewProjection() {
        if (!ShadowRenderer.ACTIVE || ShadowRenderer.PROJECTION == null || ShadowRenderer.MODELVIEW == null) {
            return null;
        }

        return ShadowRenderer.PROJECTION.copy().multiply(ShadowRenderer.MODELVIEW);
    }

    /**
     * The shadow pass model-view used to be exposed here for the chunk programs. It is no longer
     * needed: the shadow pass publishes the model-view it built to {@link
     * net.coderbot.iris.pipeline.PassMatrices} at the chunk-draw boundary (the same way modern Iris
     * hands the pass's pose stack to {@code IrisChunkShaderInterface#setModelViewMatrix}), so the
     * chunk program receives it without asking which pass is active.
     */

    // --- Entity filtering for the shadow pass ---

    private static boolean shouldRenderEntities = true;
    private static boolean shouldRenderPlayer = true;
    private static boolean shouldRenderBlockEntities = true;

    /**
     * Restores the defaults. These fields are static and therefore outlive
     * {@code destroyPipeline()}; without this a reload inherits the previous pack's shadow
     * directives, and a reload issued mid-shadow-pass inherits that pass's filtering.
     */
    public static void resetDirectives() {
        shouldRenderEntities = true;
        shouldRenderPlayer = true;
        shouldRenderBlockEntities = true;
    }

    /**
     * Set which entities / block-entities the shadow pass should render.
     * Called from {@link ShadowRenderer#renderShadows} before the entity loop.
     */
    public static void beginEntityFiltering(boolean renderEntities,
                                            boolean renderPlayer,
                                            boolean renderBlockEntities) {
        ShadowRenderingState.shouldRenderEntities = renderEntities;
        ShadowRenderingState.shouldRenderPlayer = renderPlayer;
        ShadowRenderingState.shouldRenderBlockEntities = renderBlockEntities;
    }

    /**
     * Returns {@code true} if {@code entity} should be rendered during the
     * shadow pass.  Called by {@code RenderManagerMixin}.
     */
    public static boolean shouldRenderEntity(Entity entity) {
        if (entity == null) return false;

        // Is this the local player?
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player != null && entity == mc.player) {
            return shouldRenderPlayer;
        }

        return shouldRenderEntities;
    }

    /**
     * Returns {@code true} if block entities should be rendered during the
     * shadow pass.  Called by {@code TileEntityRendererDispatcherMixin}.
     */
    public static boolean shouldRenderBlockEntities() {
        return shouldRenderBlockEntities;
    }
}
