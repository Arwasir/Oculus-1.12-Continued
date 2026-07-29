package net.coderbot.iris.mixin.vertices.immediate;

import net.coderbot.iris.vertices.ImmediateState;
import net.minecraft.client.renderer.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = EntityRenderer.class, priority = 999)
public class MixinLevelRenderer {

    @Inject(method = "renderWorldPass", at = @At("HEAD"), require = 0)
    private void iris$immediateStateBeginLevelRender(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        ImmediateState.isRenderingLevel = true;
    }

    @Inject(method = "renderWorldPass", at = @At("RETURN"), require = 0)
    private void iris$immediateStateEndLevelRender(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        ImmediateState.isRenderingLevel = false;
    }
}
