package net.coderbot.iris.mixin;

import net.coderbot.iris.Iris;
import net.coderbot.iris.pipeline.WorldRenderingPhase;
import net.minecraft.client.renderer.ItemRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Restored 2026-10-16 from the reference build (.bak-20261014-2038):
 * wraps ItemRenderer.renderItemInFirstPerson in the HAND_SOLID world-rendering phase
 * (reference bytecode: beginHand -> HAND_SOLID, endHand -> NONE).
 *
 * <p>2026-10-22: beginHand() is called here, not at the translucent terrain layer.
 * In 1.12.2 the hand is rendered after the translucent layer and after the pass-1
 * entity pass, so depthtex2 ("all non-translucent content without the hand") must
 * be copied at this point. Copying it earlier made depthtex2 identical to depthtex1.</p>
 *
 * Note: MixinScreenEffectRenderer's overlay-defer guard does NOT depend on this phase —
 * renderOverlays is called after renderItemInFirstPerson returns (phase NONE); the defer
 * keys off PendingScreenOverlays.isReplaying() instead.
 */
@Mixin(ItemRenderer.class)
public class MixinItemInHandRenderer {
    @Inject(method = "renderItemInFirstPerson(F)V", at = @At("HEAD"), require = 1)
    private void iris$beginHand(float partialTicks, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(p -> {
            p.beginHand();
            p.setPhase(WorldRenderingPhase.HAND_SOLID);
        });
    }

    @Inject(method = "renderItemInFirstPerson(F)V", at = @At("RETURN"), require = 1)
    private void iris$endHand(float partialTicks, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(p -> p.setPhase(WorldRenderingPhase.NONE));
    }
}
