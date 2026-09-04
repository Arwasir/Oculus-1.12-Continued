package net.coderbot.iris.mixin.sky;

import net.coderbot.iris.Iris;
import net.coderbot.iris.Probe;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Allows pipelines to disable the sun, moon, or both.
 * <p>
 * 1.12.2 port: targets RenderGlobal.renderSky(float, int).
 * There are exactly 3 tessellator.draw() calls in renderSky:
 *   ordinal 0 = sunrise/sunset fan
 *   ordinal 1 = sun quad  (after SUN_TEXTURES)
 *   ordinal 2 = moon quad (after MOON_PHASES_TEXTURES)
 * We @Redirect on ordinal 1 and 2 to conditionally skip the draw.
 * <p>
 * Must use full descriptor "(FI)V" because RenderGlobal has 3 overloads
 * containing "renderSky".
 */
@Mixin(RenderGlobal.class)
public class MixinLevelRenderer_SunMoonToggle {
    // TEMPORARY probe throttle (~3s at 60fps). Listed in docs/agent-handoff.md
    // cleanup. Avoids per-frame glGetInteger sync stalls (perf lesson 2026-09-02).
    // NOTE: sun and moon need SEPARATE counters — one shared counter incremented
    // twice per frame gives the moon branch odd values only, so moon%180 can never
    // hit 0 and the moon probe would be dead by construction (instrument bug 2026-09-04).
    @Unique
    private static int iris$sunProbeCounter = 0;
    @Unique
    private static int iris$moonProbeCounter = 0;

    @Inject(method = "renderSky(FI)V", at = @At("HEAD"), require = 0)
    private void iris$resetActiveUnit(float partialTicks, int pass, CallbackInfo ci) {
        // Vanilla renderSky binds SUN/MOON textures assuming active unit 0
        // (Cluster A root cause). The shadow/composite passes can leak another
        // unit; without this the sun/moon quads sample the wrong texture and
        // render as solid squares.
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
    }

    @Redirect(method = "renderSky(FI)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/Tessellator;draw()V",
                    ordinal = 1),
            require = 0)
    private void iris$redirectSunDraw(Tessellator tessellator) {
        // TEMPORARY [SKYSUN] probe (own tag: sharing [SKYTEX] with the moon branch
        // let the sun win every shared frame via the 5s window, masking the moon —
        // instrument bug 2026-09-05). Kills the active-unit-leak theory either way.
        if ((iris$sunProbeCounter++ % 180) == 0) {
            int unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE) - GL13.GL_TEXTURE0;
            int prog = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
            Probe.log("SKYSUN", "sun unit=" + unit + " prog=" + prog);
        }
        if (!Iris.getPipelineManager().getPipeline().map(WorldRenderingPipeline::shouldRenderSun).orElse(true)) {
            return; // skip draw — buffer data is discarded by next begin() call
        }
        tessellator.draw();
    }

    @Redirect(method = "renderSky(FI)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/Tessellator;draw()V",
                    ordinal = 2),
            require = 0)
    private void iris$redirectMoonDraw(Tessellator tessellator) {
        // TEMPORARY [SKYMOON] probe: own tag (see sun branch comment). Also answers
        // whether the ordinal-2 redirect applies at all (silence here + sun firing
        // would mean require=0 silently skipped the moon target).
        if ((iris$moonProbeCounter++ % 180) == 0) {
            int unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE) - GL13.GL_TEXTURE0;
            int prog = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
            Probe.log("SKYMOON", "moon unit=" + unit + " prog=" + prog);
        }
        if (!Iris.getPipelineManager().getPipeline().map(WorldRenderingPipeline::shouldRenderMoon).orElse(true)) {
            return; // skip draw — buffer data is discarded by next begin() call
        }
        tessellator.draw();
    }
}
