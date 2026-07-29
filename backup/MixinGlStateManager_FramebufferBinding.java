package net.coderbot.iris.mixin;

import org.lwjgl.opengl.GL11;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL30;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A simple optimization to avoid redundant glBindFramebuffer calls, works in principle the same as things like
 * glBindTexture in GlStateManager.
 */
@Mixin(GlStateManager.class)
public class MixinGlStateManager_FramebufferBinding {
    private static int iris$drawFramebuffer = 0;
    private static int iris$readFramebuffer = 0;

    @Inject(method = "_glBindFramebuffer(II)V", at = @At("HEAD"), cancellable = true, require = 0)
    private static void iris$avoidRedundantBind(int target, int framebuffer, CallbackInfo ci) {
        if (target == GlConst.GL_FRAMEBUFFER) {
            if (iris$drawFramebuffer == target && iris$readFramebuffer == target) {
                ci.cancel();
            } else {
                iris$drawFramebuffer = framebuffer;
                iris$readFramebuffer = framebuffer;
            }
        } else if (target == GL30C.GL_DRAW_FRAMEBUFFER) {
            if (iris$drawFramebuffer == target) {
                ci.cancel();
            } else {
                iris$drawFramebuffer = framebuffer;
            }
        } else if (target == GL30C.GL_READ_FRAMEBUFFER) {
            if (iris$readFramebuffer == target) {
                ci.cancel();
            } else {
                iris$readFramebuffer = framebuffer;
            }
        } else {
            throw new IllegalStateException("Invalid framebuffer target: " + target);
        }
    }

    @Inject(method = "_glDeleteFramebuffers(I)V", at = @At("HEAD"), require = 0)
    private static void iris$trackFramebufferDelete(int framebuffer, CallbackInfo ci) {
        if (iris$drawFramebuffer == framebuffer) {
            iris$drawFramebuffer = 0;
        }

        if (iris$readFramebuffer == framebuffer) {
            iris$readFramebuffer = 0;
        }
    }
}