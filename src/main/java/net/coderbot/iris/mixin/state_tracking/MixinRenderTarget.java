package net.coderbot.iris.mixin.state_tracking;

import net.coderbot.iris.Iris;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * This mixin listens for code that binds a different framebuffer from the main minecraft framebuffer, and then disables
 * shaders accordingly.
 */
@Mixin(targets = "net.minecraft.client.shader.Framebuffer", remap = false)
public class MixinRenderTarget {
    @Inject(method = "bindFramebuffer", at = @At("RETURN"), require = 0)
    private void iris$onBindFramebuffer(boolean bl, CallbackInfo ci) {
        boolean mainBound = (Object) this == Minecraft.getMinecraft().getFramebuffer();

        Iris.getPipelineManager().getPipeline()
                .ifPresent(pipeline -> pipeline.getRenderTargetStateListener().setIsMainBound(mainBound));
    }
}
