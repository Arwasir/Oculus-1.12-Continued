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

    // 1.12.2 port note: this is the vanilla-path pass binding, mirroring Iris 1.16.5's
    // MixinGlStateManager.iris$beforeDrawArrays (which hooks GlStateManager._drawArrays).
    // Every vanilla immediate-mode draw (sky, clouds, entities, particles, weather, world
    // border, hand) ends up in GlStateManager.glDrawArrays (WorldVertexBufferUploader.draw
    // and VertexBuffer.drawArrays both call it), so syncing the pipeline here binds the
    // gbuffer pass for the current phase right before the draw.
    //
    // The previous attempt hooked WorldVertexBufferUploader.draw via
    // mixin/vertices/immediate/MixinBufferSource with remap=false; that inject was dead in
    // production because WorldVertexBufferUploader is renamed to bve in SRG and remap=false
    // skips the refmap, so "draw" never matched func_181679_a (require=0 -> silent). Sky and
    // clouds therefore drew with no gbuffer program bound -> plain vanilla clouds.
    @Inject(method = "glDrawArrays", at = @At("HEAD"), require = 0)
    private static void iris$beforeDrawArrays(int mode, int first, int count, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(WorldRenderingPipeline::syncProgram);
    }
}
