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
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Allows pipelines to disable the sun, moon, or both.
 * <p>
 * 1.12.2 port: targets RenderGlobal.renderSky(float, int), clears the Tessellator buffer
 * before sun/moon draw calls so the empty buffer skips the draw.
 * Note: SUN_TEXTURES and MOON_PHASES_TEXTURES are the field names in 1.12.2
 * (not SUN_LOCATION/MOON_LOCATION as in 1.16+).
 */
@Mixin(RenderGlobal.class)
public class MixinLevelRenderer_SunMoonToggle {
    @Unique
    private void iris$emptyBuilder() {
        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        builder.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        builder.finishDrawing();
    }

    @Inject(method = "renderSky",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/Tessellator;draw()V"),
            slice = @Slice(
                    from = @At(value = "FIELD",
                            target = "Lnet/minecraft/client/renderer/RenderGlobal;SUN_TEXTURES:Lnet/minecraft/util/ResourceLocation;"),
                    to = @At(value = "FIELD",
                            target = "Lnet/minecraft/client/renderer/RenderGlobal;MOON_PHASES_TEXTURES:Lnet/minecraft/util/ResourceLocation;")),
            allow = 1)
    private void iris$beforeDrawSun(CallbackInfo ci) {
        if (!Iris.getPipelineManager().getPipeline().map(WorldRenderingPipeline::shouldRenderSun).orElse(true)) {
            iris$emptyBuilder();
        }
    }

    @Inject(method = "renderSky",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/Tessellator;draw()V"),
            slice = @Slice(
                    from = @At(value = "FIELD",
                            target = "Lnet/minecraft/client/renderer/RenderGlobal;MOON_PHASES_TEXTURES:Lnet/minecraft/util/ResourceLocation;")),
            allow = 1)
    private void iris$beforeDrawMoon(CallbackInfo ci) {
        if (!Iris.getPipelineManager().getPipeline().map(WorldRenderingPipeline::shouldRenderMoon).orElse(true)) {
            iris$emptyBuilder();
        }
    }
}
