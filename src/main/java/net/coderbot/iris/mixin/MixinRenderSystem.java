package net.coderbot.iris.mixin;

import net.coderbot.iris.Iris;
import net.coderbot.iris.gl.GLDebug;
import net.coderbot.iris.gl.IrisRenderSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.renderer.GlStateManager", remap = false)
public class MixinRenderSystem {
    @Inject(method = "initRenderer", at = @At("RETURN"), require = 0)
    private static void iris$onRendererInit(int debugVerbosity, boolean alwaysFalse, CallbackInfo ci) {
        GLDebug.initRenderer();
        IrisRenderSystem.initRenderer();
        Iris.onRenderSystemInit();
    }
}
