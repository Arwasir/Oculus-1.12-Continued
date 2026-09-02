package net.coderbot.iris.mixin.fabulous;

import net.coderbot.iris.Iris;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public class MixinDisableFabulousGraphics {
    @Inject(method = "onResourceManagerReload", at = @At("HEAD"))
    private void iris$disableFabulousGraphicsOnResourceReload(CallbackInfo ci) {
        iris$disableFabulousGraphics();
    }

    // This method is called whenever the user tries to change the graphics mode.
    // We can still revert / intercept the change at the head of the method.
    @Inject(method = "allChanged", at = @At("HEAD"))
    private void iris$disableFabulousGraphicsOnLevelRendererReload(CallbackInfo ci) {
        iris$disableFabulousGraphics();
    }

    @Unique
    private void iris$disableFabulousGraphics() {
        if (!Iris.getIrisConfig().areShadersEnabled()) {
            // Nothing to do here, shaders are disabled.
            return;
        }

        // 1.12.2 has no FABULOUS graphics mode, only fancy/fast. No-op.
    }
}
