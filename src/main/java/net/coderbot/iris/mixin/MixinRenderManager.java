package net.coderbot.iris.mixin;

import net.coderbot.iris.shadows.ShadowRenderingState;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Gates entity rendering during the shadow pass.
 *
 * <p>The fork (net.oculus) uses this mixin for two purposes:</p>
 * <ol>
 *   <li>Cancels entities that the shader pack doesn't want in the shadow map
 *       ({@code shouldRenderEntity}), and</li>
 *   <li>Captures the current entity id for uniform lookup.</li>
 * </ol>
 *
 * <p>In this port we implement (1) only; the entity id capture is already handled
 * by {@code EntityRenderStateShard} in the main pass.  During the shadow pass the
 * vanilla entity loop ({@code RenderGlobal.renderEntities}) calls
 * {@code renderEntityStatic} for every entity; this inject cancels any entity that
 * fails the shadow pack's filtering.  The cancel propagates through the vanilla
 * rendering pipeline so that the entity's model is never uploaded — no wasted GPU
 * work.</p>
 *
 * <p>Restored 2026-09-27 (R2): the whole filter was dropped from the tree before
 * the b2e622b73 snapshot (leaving an empty shell), so pack shadow-entity flags
 * were silently ignored. Targets verified against the 1.12.2 decompile
 * (RenderManager:349/435) before restoring.</p>
 */
@Mixin(targets = "net.minecraft.client.renderer.entity.RenderManager")
public class MixinRenderManager {

    /**
     * HEAD-inject on {@code renderEntityStatic(Entity, float, boolean)}.
     * During the shadow pass, cancels entities that the shader pack doesn't
     * want rendered into the shadow map.
     */
    @Inject(method = "renderEntityStatic", at = @At("HEAD"), cancellable = true, require = 1)
    private void iris$shadowEntityFilter(Entity entityIn, float partialTicks,
                                         boolean p_188388_3_, CallbackInfo ci) {
        if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()
                && !ShadowRenderingState.shouldRenderEntity(entityIn)) {
            ci.cancel();
        }
    }

    /**
     * HEAD-inject on {@code renderMultipass(Entity, float)}.
     * Same filtering as {@code renderEntityStatic} — the multipass path is used
     * for translucent entity overlays; it must respect the same shadow filtering.
     */
    @Inject(method = "renderMultipass", at = @At("HEAD"), cancellable = true, require = 1)
    private void iris$shadowMultipassFilter(Entity entityIn, float partialTicks,
                                            CallbackInfo ci) {
        if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()
                && !ShadowRenderingState.shouldRenderEntity(entityIn)) {
            ci.cancel();
        }
    }
}
