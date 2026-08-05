package net.coderbot.iris.mixin.statelisteners;

import net.minecraft.client.renderer.GlStateManager;
import net.coderbot.iris.gl.state.StateUpdateNotifiers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GlStateManager.class)
public class MixinGlStateManager {
    private static Runnable fogToggleListener;
    private static Runnable fogModeListener;
    private static Runnable fogStartListener;
    private static Runnable fogEndListener;
    private static Runnable fogDensityListener;
    private static Runnable blendFuncListener;

    static {
        StateUpdateNotifiers.fogToggleNotifier = listener -> fogToggleListener = listener;
        StateUpdateNotifiers.fogModeNotifier = listener -> fogModeListener = listener;
        StateUpdateNotifiers.fogStartNotifier = listener -> fogStartListener = listener;
        StateUpdateNotifiers.fogEndNotifier = listener -> fogEndListener = listener;
        StateUpdateNotifiers.fogDensityNotifier = listener -> fogDensityListener = listener;
        StateUpdateNotifiers.blendFuncNotifier = listener -> blendFuncListener = listener;
    }

    @Inject(method = {"enableFog", "disableFog"}, at = @At("RETURN"), require = 0)
    private static void iris$onFogToggle(CallbackInfo ci) {
        if (fogToggleListener != null) {
            fogToggleListener.run();
        }
    }

    @Inject(method = "setFog", at = @At("RETURN"), require = 0)
    private static void iris$onFogMode(GlStateManager.FogMode mode, CallbackInfo ci) {
        if (fogModeListener != null) {
            fogModeListener.run();
        }
    }

    @Inject(method = "setFogDensity", at = @At("RETURN"), require = 0)
    private static void iris$onFogDensity(float density, CallbackInfo ci) {
        if (fogDensityListener != null) {
            fogDensityListener.run();
        }
    }

    @Inject(method = "setFogStart", at = @At("RETURN"), require = 0)
    private static void iris$onFogStart(float start, CallbackInfo ci) {
        if (fogStartListener != null) {
            fogStartListener.run();
        }
    }

    @Inject(method = "setFogEnd", at = @At("RETURN"), require = 0)
    private static void iris$onFogEnd(float end, CallbackInfo ci) {
        if (fogEndListener != null) {
            fogEndListener.run();
        }
    }

    @Inject(method = "tryBlendFuncSeparate(IIII)V", at = @At("RETURN"), require = 0)
    private static void iris$onBlendFunc(int srcRgb, int dstRgb, int srcAlpha, int dstAlpha, CallbackInfo ci) {
        if (blendFuncListener != null) {
            blendFuncListener.run();
        }
    }
}
