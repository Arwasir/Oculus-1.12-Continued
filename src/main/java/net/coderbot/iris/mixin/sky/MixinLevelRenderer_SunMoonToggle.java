package net.coderbot.iris.mixin.sky;

import net.coderbot.iris.Iris;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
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

    @Redirect(method = "renderSky(FI)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/Tessellator;draw()V",
                    ordinal = 1),
            require = 0)
    private void iris$redirectSunDraw(Tessellator tessellator) {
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
        if (!Iris.getPipelineManager().getPipeline().map(WorldRenderingPipeline::shouldRenderMoon).orElse(true)) {
            return; // skip draw — buffer data is discarded by next begin() call
        }
        tessellator.draw();
    }
}
