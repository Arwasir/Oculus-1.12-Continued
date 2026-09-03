package net.coderbot.iris.mixin.sky;

import net.coderbot.iris.Iris;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Allows pipelines to disable the sun, moon, or both.
 * <p>
 * 1.12.2 port: targets RenderGlobal.renderSky(float, int).
 * There are exactly 3 tessellator.draw() calls in renderSky:
 *   ordinal 0 = sunrise/sunset fan
 *   ordinal 1 = sun quad  (after SUN_TEXTURES)
 *   ordinal 2 = moon quad (after MOON_PHASES_TEXTURES)
 * We inject before ordinal 1 (sun) and ordinal 2 (moon).
 * <p>
 * Note: must use full method descriptor "(FI)V" because RenderGlobal has
 * 3 overloads: (BufferBuilder,float,boolean), void(), (float,int).
 */
@Mixin(RenderGlobal.class)
public class MixinLevelRenderer_SunMoonToggle {
    @Unique
    private void iris$emptyBuilder() {
        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        builder.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        builder.finishDrawing();
    }

    @Inject(method = "renderSky(FI)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/Tessellator;draw()V",
                    ordinal = 1),
            require = 0)
    private void iris$beforeDrawSun(CallbackInfo ci) {
        if (!Iris.getPipelineManager().getPipeline().map(WorldRenderingPipeline::shouldRenderSun).orElse(true)) {
            iris$emptyBuilder();
        }
    }

    @Inject(method = "renderSky(FI)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/Tessellator;draw()V",
                    ordinal = 2),
            require = 0)
    private void iris$beforeDrawMoon(CallbackInfo ci) {
        if (!Iris.getPipelineManager().getPipeline().map(WorldRenderingPipeline::shouldRenderMoon).orElse(true)) {
            iris$emptyBuilder();
        }
    }
}
