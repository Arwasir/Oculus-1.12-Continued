package net.coderbot.iris.mixin.vertices.immediate;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.coderbot.iris.vertices.ExtendingBufferBuilder;
import net.coderbot.iris.vertices.ImmediateState;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiBufferSource.BufferSource.class)
public class MixinBufferSource {
    @Redirect(method = "getBuffer(Lnet/minecraft/client/renderer/RenderType;)Lcom/mojang/blaze3d/vertex/VertexConsumer;",
            at = @At(value = "INVOKE",
                    target = "com/mojang/blaze3d/vertex/BufferBuilder.begin (ILcom/mojang/blaze3d/vertex/VertexFormat;)V"),
            require = 0)
    private void iris$redirectBegin(BufferBuilder bufferBuilder, int drawMode, VertexFormat vertexFormat) {
        if (iris$notRenderingLevel()) {
            ((ExtendingBufferBuilder) bufferBuilder).iris$beginWithoutExtending(drawMode, vertexFormat);
        } else {
            bufferBuilder.begin(drawMode, vertexFormat);
        }
    }

    @Inject(method = "endBatch(Lnet/minecraft/client/renderer/RenderType;)V",
            at = @At(value = "INVOKE",
                    target = "net/minecraft/client/renderer/RenderType.end (Lcom/mojang/blaze3d/vertex/BufferBuilder;III)V"),
            require = 0)
    private void iris$beforeFlushBuffer(RenderType renderType, CallbackInfo ci) {
        if (iris$notRenderingLevel()) {
            ImmediateState.renderWithExtendedVertexFormat = false;
        }
    }

    @Inject(method = "endBatch(Lnet/minecraft/client/renderer/RenderType;)V",
            at = @At(value = "INVOKE",
                    target = "net/minecraft/client/renderer/RenderType.end (Lcom/mojang/blaze3d/vertex/BufferBuilder;III)V",
                    shift = At.Shift.AFTER),
            require = 0)
    private void iris$afterFlushBuffer(RenderType renderType, CallbackInfo ci) {
        if (iris$notRenderingLevel()) {
            ImmediateState.renderWithExtendedVertexFormat = true;
        }
    }

    private boolean iris$notRenderingLevel() {
        return !ImmediateState.isRenderingLevel;
    }
}
