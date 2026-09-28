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

    public static Matrix4f getShadowOrthoMatrix() {
        return ShadowRenderer.ACTIVE ? ShadowRenderer.PROJECTION.copy() : null;
    }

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
