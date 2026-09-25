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

    @Inject(method = "enableTexture2D", at = @At("HEAD"), require = 1)
    private static void iris$onEnableTexture(CallbackInfo ci) {
        // 1.12.2: OVERLAY_TEXTURE_UNIT == LIGHTMAP_TEXTURE_UNIT == 1, so an overlay branch
        // after the lightmap branch is unreachable dead code. Overlay is not tracked on this
        // version; InputAvailability.overlay stays false (see IrisSamplers).
        if (activeTextureUnit == IrisSamplers.ALBEDO_TEXTURE_UNIT) {
            StateTracker.INSTANCE.albedoSampler = true;
        } else if (activeTextureUnit == IrisSamplers.LIGHTMAP_TEXTURE_UNIT) {
            StateTracker.INSTANCE.lightmapSampler = true;
        } else {
            return;
        }

        Iris.getPipelineManager().getPipeline().ifPresent(p -> p.setInputs(StateTracker.INSTANCE.getInputs()));
    }

    @Inject(method = "disableTexture2D", at = @At("HEAD"), require = 1)
    private static void iris$onDisableTexture(CallbackInfo ci) {
        // Unit 1 is shared by the lightmap and the item glint/overlay in 1.12.2. Disables on
        // that unit come from item/GUI rendering, not from the world pass, where the lightmap
        // is always enabled around the block layers. Clearing lightmapSampler here made any
        // program rebuilt at that instant bind whitePixel instead of the lightmap and render
        // fullbright — the source of the non-deterministic post-reload white mobs.
        // 2026-09-12: do not clear albedoSampler either. In 1.12.2 RenderGlobal.drawSelectionBox
        // (block outline, i.e. simply looking at a block) calls disableTexture2D on unit 0 in the
        // middle of world rendering. Clearing the flag here re-matched every following program to
        // an untextured variant, which is why particles, torch flames and the sun sprite lost
        // their alpha the moment the crosshair touched a block, and why the sun quad showed a
        // hard rectangular seam against the sky. Enabling still sets the flags, so the world pass
        // keeps its samplers; the disable side is what produced the mid-frame regressions.
        // Restored 2026-09-25: an uncommitted workdir edit had resurrected the flag-clearing
        // (plus a dead overlay branch — OVERLAY==LIGHTMAP==1, unreachable) and weakened
        // require to 0, bringing the hover-alpha bug back. This is the fix; do not re-add
        // clearing on the disable path.
        //
        // The injection itself is kept (rather than deleting the mixin) so the `require = 1`
        // contract still proves the target resolves in production; only the state change is gone.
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
