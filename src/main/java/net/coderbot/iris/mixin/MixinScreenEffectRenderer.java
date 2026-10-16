package net.coderbot.iris.mixin;

import net.coderbot.iris.Iris;
import net.coderbot.iris.pipeline.DeferredWorldRenderingPipeline;
import net.coderbot.iris.pipeline.PendingScreenOverlays;
import net.minecraft.client.renderer.ItemRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 2026-10-12 (#task4 overlays): proven eaten-by-composite — ItemRenderer.renderOverlays
 * runs inside EntityRenderer.renderHand while our gbuffer is bound; finalize only runs
 * at renderWorld RETURN, so the composite overwrites the overlay. Water overlay is
 * skipped (pack tints via composite isEyeInWater branch); fire/block overlays are
 * deferred to MixinLevelRenderer.iris$endLevelRender (main FBO, after finalize).
 *
 * 2026-10-16 (registration + reentrancy fix): this class was missing from
 * mixins.oculus.json in every deployed jar (dropped by aa9cad586, never re-added),
 * so none of the above ever ran. The 10-15 phase==HAND_SOLID guard was also wrong:
 * EntityRenderer.renderHand calls renderOverlays at line 834, AFTER
 * renderItemInFirstPerson returned (826-827) — the phase there is NONE, so the guard
 * never fired. Defer now fires on every live call while a Deferred pipeline is
 * active; PendingScreenOverlays.isReplaying() stops the endLevelRender replay from
 * re-deferring itself (the replay draws the overlays for real).
 */
@Mixin(ItemRenderer.class)
public class MixinScreenEffectRenderer {
    @Inject(method = "renderWaterOverlayTexture", at = @At("HEAD"), cancellable = true, require = 1)
    private void iris$skipWaterOverlay(float partialTicks, CallbackInfo ci) {
        boolean skip = Iris.getPipelineManager().getPipeline()
                .filter(p -> p instanceof DeferredWorldRenderingPipeline)
                .map(p -> !p.shouldRenderUnderwaterOverlay())
                .orElse(false);
        if (skip) {
            ci.cancel();
        }
    }

    @Inject(method = "renderOverlays", at = @At("HEAD"), cancellable = true, require = 1)
    private void iris$deferOverlays(float partialTicks, CallbackInfo ci) {
        boolean defer = !PendingScreenOverlays.isReplaying()
                && Iris.getPipelineManager().getPipeline()
                        .filter(p -> p instanceof DeferredWorldRenderingPipeline)
                        .isPresent();
        if (defer) {
            PendingScreenOverlays.defer();
            ci.cancel();
        }
    }
}
