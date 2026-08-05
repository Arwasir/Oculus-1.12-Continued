package net.coderbot.batchedentityrendering.mixin;

import net.coderbot.batchedentityrendering.impl.DrawCallTrackingRenderBuffers;
import net.coderbot.batchedentityrendering.impl.Groupable;
import net.coderbot.batchedentityrendering.impl.RenderBuffersExt;
import net.minecraft.client.renderer.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = EntityRenderer.class, priority = 999)
public class MixinLevelRenderer {
    @Unique
    private Groupable iris$groupable;

    @Inject(method = "renderWorld", at = @At("HEAD"), require = 0)
    private void batchedentityrendering$beginLevelRender(float partialTicks, long finishTimeNano, CallbackInfo ci) {
    }

    @Inject(method = "renderWorld", at = @At("RETURN"), require = 0)
    private void batchedentityrendering$endLevelRender(float partialTicks, long finishTimeNano, CallbackInfo ci) {
    }
}
