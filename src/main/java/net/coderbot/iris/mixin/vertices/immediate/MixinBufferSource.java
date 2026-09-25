package net.coderbot.iris.mixin.vertices.immediate;

import net.coderbot.iris.Iris;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.coderbot.iris.vertices.ImmediateState;
import net.minecraft.client.renderer.BufferBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.renderer.WorldVertexBufferUploader", remap = false)
public class MixinBufferSource {

    private boolean iris$notRenderingLevel() {
        return !ImmediateState.isRenderingLevel;
    }

    @Inject(method = "draw", at = @At("HEAD"), require = 0)
    private void iris$beforeDraw(BufferBuilder buffer, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(WorldRenderingPipeline::syncProgram);
    }
}
