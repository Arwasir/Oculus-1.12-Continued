package net.coderbot.iris.mixin;

import net.coderbot.iris.rendertarget.Blaze3dRenderTargetExt;
import net.minecraft.client.shader.Framebuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Allows Iris to detect when the depth texture was re-created, so we can re-attach it
 * to the shader framebuffers. See DeferredWorldRenderingPipeline and RenderTargets.
 */
@Mixin(targets = "net.minecraft.client.shader.Framebuffer", remap = false)
public class MixinRenderTarget implements Blaze3dRenderTargetExt {
    private int iris$depthBufferVersion;
    private int iris$colorBufferVersion;

    @Inject(method = "deleteFramebuffers", at = @At("HEAD"), require = 0)
    private void iris$onDestroyBuffers(CallbackInfo ci) {
        iris$depthBufferVersion++;
        iris$colorBufferVersion++;
    }

    @Override
    public int iris$getDepthBufferVersion() {
        return iris$depthBufferVersion;
    }

    @Override
    public int iris$getColorBufferVersion() {
        return iris$colorBufferVersion;
    }
}
