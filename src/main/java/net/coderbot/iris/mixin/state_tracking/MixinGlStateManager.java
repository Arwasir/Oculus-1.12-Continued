package net.coderbot.iris.mixin.state_tracking;

import net.minecraft.client.renderer.GlStateManager;
import net.coderbot.iris.Iris;
import net.coderbot.iris.gbuffer_overrides.state.StateTracker;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.coderbot.iris.samplers.IrisSamplers;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GlStateManager.class)
public class MixinGlStateManager {
    @Shadow
    private static int activeTextureUnit;

    @Inject(method = "enableTexture2D", at = @At("HEAD"), require = 0)
    private static void iris$onEnableTexture(CallbackInfo ci) {
        if (activeTextureUnit == IrisSamplers.ALBEDO_TEXTURE_UNIT) {
            StateTracker.INSTANCE.albedoSampler = true;
        } else if (activeTextureUnit == IrisSamplers.LIGHTMAP_TEXTURE_UNIT) {
            StateTracker.INSTANCE.lightmapSampler = true;
        } else if (activeTextureUnit == IrisSamplers.OVERLAY_TEXTURE_UNIT) {
            StateTracker.INSTANCE.overlaySampler = true;
        } else {
            return;
        }

        Iris.getPipelineManager().getPipeline().ifPresent(p -> p.setInputs(StateTracker.INSTANCE.getInputs()));
    }

    @Inject(method = "disableTexture2D", at = @At("HEAD"), require = 0)
    private static void iris$onDisableTexture(CallbackInfo ci) {
        if (activeTextureUnit == IrisSamplers.ALBEDO_TEXTURE_UNIT) {
            StateTracker.INSTANCE.albedoSampler = false;
        } else if (activeTextureUnit == IrisSamplers.LIGHTMAP_TEXTURE_UNIT) {
            StateTracker.INSTANCE.lightmapSampler = false;
        } else if (activeTextureUnit == IrisSamplers.OVERLAY_TEXTURE_UNIT) {
            StateTracker.INSTANCE.overlaySampler = false;
        } else {
            return;
        }

        Iris.getPipelineManager().getPipeline().ifPresent(p -> p.setInputs(StateTracker.INSTANCE.getInputs()));
    }
}
