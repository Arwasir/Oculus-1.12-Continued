package net.coderbot.iris.mixin.state_tracking;

import net.coderbot.iris.Iris;
import net.minecraft.client.shader.ShaderGroup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ShaderGroup.class)
public class MixinPostChain {
    @Inject(method = "process", at = @At("HEAD"))
    private void iris$beforeProcess(float partialTicks, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> pipeline.getRenderTargetStateListener().beginPostChain());
    }

    @Inject(method = "process", at = @At("RETURN"))
    private void iris$afterProcess(float partialTicks, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> pipeline.getRenderTargetStateListener().endPostChain());
    }
}
