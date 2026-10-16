package net.coderbot.iris.mixin.sky;

import net.coderbot.iris.Iris;
import net.coderbot.iris.gbuffer_overrides.matching.InputAvailability;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;

/**
 * 1.12.2 port of the upstream sun/moon toggle (upstream targeted the modern
 * LevelRenderer; here the vanilla quads live in RenderGlobal.renderSky).
 *
 * When a shader pipeline is active the pack draws its own sun/moon sprites, so
 * the vanilla textured quads must not leak through. They did (blue square next
 * to the moon, Sildur's screenshots 2026-09-25) because the old mixin targeted
 * the vendored LevelRenderer stub and was dead at runtime.
 *
 * Each vanilla quad is skipped by discarding its queued vertices: reset()
 * zeroes the count, finishDrawing() closes the build (begin() would throw
 * "Already building!"), and Tessellator.draw() becomes a no-op through the
 * vertexCount guard in WorldVertexBufferUploader.
 */
@Mixin(RenderGlobal.class)
public class MixinRenderGlobal_SunMoonToggle {
    @Unique
    private static void iris$drawOrSkip(Tessellator tessellator, boolean shouldRender) {
        if (shouldRender) {
            tessellator.draw();
            return;
        }

        BufferBuilder buffer = tessellator.getBuffer();
        buffer.reset();
        buffer.finishDrawing();
        tessellator.draw();
    }

    @Redirect(method = "renderSky",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/Tessellator;draw()V"),
            slice = @Slice(
                    from = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/RenderGlobal;SUN_TEXTURES:Lnet/minecraft/util/ResourceLocation;"),
                    to = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/RenderGlobal;MOON_PHASES_TEXTURES:Lnet/minecraft/util/ResourceLocation;")),
            allow = 1, require = 0)
    private void iris$drawSun(Tessellator tessellator) {
        // 2026-10-13 (#task1): narrow the phase like the reference MixinSkyRenderer
        // (SUN/MOON stages) and pin textured inputs for the POSITION_TEX quad —
        // the renderSky span runs untextured (see MixinLevelRenderer.iris$beginSky).
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> {
            pipeline.setInputs(new InputAvailability(true, true, false));
            pipeline.setPhase(net.coderbot.iris.pipeline.WorldRenderingPhase.SUN);
        });
        iris$drawOrSkip(tessellator,
                Iris.getPipelineManager().getPipeline().map(WorldRenderingPipeline::shouldRenderSun).orElse(true));
    }

    @Redirect(method = "renderSky",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/Tessellator;draw()V"),
            slice = @Slice(
                    from = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/RenderGlobal;MOON_PHASES_TEXTURES:Lnet/minecraft/util/ResourceLocation;"),
                    to = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;getStarBrightness(F)F")),
            allow = 1, require = 0)
    private void iris$drawMoon(Tessellator tessellator) {
        // 2026-10-13 (#task1): same narrowing as the sun quad above (MOON stage).
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> {
            pipeline.setInputs(new InputAvailability(true, true, false));
            pipeline.setPhase(net.coderbot.iris.pipeline.WorldRenderingPhase.MOON);
        });
        iris$drawOrSkip(tessellator,
                Iris.getPipelineManager().getPipeline().map(WorldRenderingPipeline::shouldRenderMoon).orElse(true));
    }
}
