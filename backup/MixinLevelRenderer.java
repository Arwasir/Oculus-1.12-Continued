package net.coderbot.batchedentityrendering.mixin;

import net.coderbot.iris.compat.sodium.wrapper.vertex.PoseStack;
import net.coderbot.iris.compat.sodium.wrapper.math.Matrix4f;
import net.coderbot.batchedentityrendering.impl.DrawCallTrackingRenderBuffers;
import net.coderbot.batchedentityrendering.impl.Groupable;
import net.coderbot.batchedentityrendering.impl.RenderBuffersExt;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

@Mixin(value = LevelRenderer.class, priority = 999)
public class MixinLevelRenderer {
    @Shadow
    private RenderBuffers renderBuffers;

    @Unique
    private Groupable groupable;

    @Inject(method = "renderLevel", at = @At("HEAD"), require = 0)
    private void batchedentityrendering$beginLevelRender(PoseStack poseStack, float f, long l, boolean bl, ActiveRenderInfo camera, GameRenderer gameRenderer, LightTexture lightTexture, Matrix4f matrix4f, CallbackInfo ci) {
        if (renderBuffers instanceof DrawCallTrackingRenderBuffers) {
            ((DrawCallTrackingRenderBuffers) renderBuffers).resetDrawCounts();
        }

        ((RenderBuffersExt) renderBuffers).beginLevelRendering();
        MultiBufferSource provider = renderBuffers.bufferSource();

        if (provider instanceof Groupable) {
            groupable = (Groupable) provider;
        }
    }

    @Inject(method = "renderLevel", at = @At("RETURN"), require = 0)
    private void batchedentityrendering$endLevelRender(PoseStack poseStack, float f, long l, boolean bl, ActiveRenderInfo camera, GameRenderer gameRenderer, LightTexture lightTexture, Matrix4f matrix4f, CallbackInfo ci) {
        ((RenderBuffersExt) renderBuffers).endLevelRendering();
        groupable = null;
    }
}
