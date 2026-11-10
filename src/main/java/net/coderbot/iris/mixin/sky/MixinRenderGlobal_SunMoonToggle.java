package net.coderbot.iris.mixin.sky;

import net.coderbot.iris.Iris;
import net.coderbot.iris.gbuffer_overrides.matching.InputAvailability;
import net.coderbot.iris.pipeline.WorldRenderingPhase;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.VertexBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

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
 * zeroes the count and finishDrawing() closes the build (begin() would throw
 * "Already building!"). Tessellator.draw() must NOT be called on the skip path:
 * in 1.12.2 it is finishDrawing() + upload, so it closes a buffer that is no
 * longer building and throws IllegalStateException("Not building!"). That crash
 * is what Sundial Lite (shaders.properties: sun = false) hit on 2026-11-05.
 *
 * 2026-10-18 — WHY THE 2026-10-13 BUILD WAS SILENT: the method spec was the bare
 * name "renderSky", and the generated refmap (vintagium.mixins.refmap.json in
 * the deployed jar) resolved it to the PRIVATE sky-dome builder
 * renderSky(BufferBuilder, float, boolean) = func_174968_a instead of the public
 * quad-drawing renderSky(FI)V = func_174976_a (checked against mcp-srg.srg), so
 * the redirects could never match the sun/moon quads. The slice FIELD anchors
 * were also left without an explicit opcode (Mixin treats those as GETFIELD by
 * default, the real accesses are GETSTATIC). With require = 0 both mistakes
 * failed silently — [PASS] never saw a SUN/MOON phase in the 2026-10-14 session.
 * Keep the descriptor "renderSky(FI)V" and require = 1: any future mismatch must
 * be loud.
 *
 * 2026-10-19 — slices abandoned. Two builds crashed at startup on their anchors:
 * "Scanned 0 target(s)" (to = World.getStarBrightness, but the bytecode owner is
 * WorldClient) and InvalidSliceException "Range(600 -> 50)" (to =
 * GlStateManager.disableTexture2D, which renderSky also calls earlier, so Mixin
 * paired the first occurrence with the later moon FIELD anchor). Both redirects
 * now address the draws by ordinal inside renderSky: #0 = sunrise/sunset fan
 * (conditional), #1 = sun, #2 = moon, #3 = black funnel box (conditional, below
 * the horizon). The old "#0 = horizon gradient" note was wrong: the gradient is
 * the glSkyList VBO/display list, not a Tessellator draw. No slice, no
 * field/method anchors left to remap.
 */
@Mixin(RenderGlobal.class)
public class MixinRenderGlobal_SunMoonToggle {
    @Unique
    private static void iris$drawOrSkip(Tessellator tessellator, boolean shouldRender) {
        if (shouldRender) {
            tessellator.draw();
            return;
        }

        // Discard the queued quad and close the build. Do not call tessellator.draw():
        // Tessellator.draw() is BufferBuilder.finishDrawing() + upload, so it would
        // finish a buffer that is no longer building and throw "Not building!".
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.reset();
        buffer.finishDrawing();
    }

    // Ordinal 1 of the Tessellator.draw() calls in renderSky: #0 is the
    // sunrise/sunset fan, #1 the sun quad, #2 the moon quad, #3 the funnel box.
    @Redirect(method = "renderSky(FI)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/Tessellator;draw()V", ordinal = 1),
            allow = 1, require = 1)
    private void iris$drawSun(Tessellator tessellator) {
        // 2026-10-13 (#task1): narrow the phase like the reference MixinSkyRenderer
        // (SUN/MOON stages) and pin textured inputs for the POSITION_TEX quad —
        // the renderSky span runs untextured (see MixinLevelRenderer.iris$beginSky).
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> {
            pipeline.setInputs(new InputAvailability(true, true, false));
            pipeline.setPhase(WorldRenderingPhase.SUN);
        });
        iris$drawOrSkip(tessellator,
                Iris.getPipelineManager().getPipeline().map(WorldRenderingPipeline::shouldRenderSun).orElse(true));
    }

    // 2026-10-19 — no slice. Both slice attempts failed at transformer time:
    //   * to = World.getStarBrightness(F)F never matched (the bytecode owner is
    //     WorldClient: RenderGlobal.world is declared WorldClient) -> empty slice,
    //     "Scanned 0 target(s)";
    //   * to = GlStateManager.disableTexture2D()V matched an EARLIER call (renderSky
    //     also disables textures near its start), so Mixin paired it with the later
    //     moon FIELD anchor and threw InvalidSliceException "Range(600 -> 50)".
    // Ordinal 2 is the third Tessellator.draw() in renderSky (see iris$drawSun).
    @Redirect(method = "renderSky(FI)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/Tessellator;draw()V", ordinal = 2),
            allow = 1, require = 1)
    private void iris$drawMoon(Tessellator tessellator) {
        // 2026-10-13 (#task1): same narrowing as the sun quad above (MOON stage).
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> {
            pipeline.setInputs(new InputAvailability(true, true, false));
            pipeline.setPhase(WorldRenderingPhase.MOON);
        });
        iris$drawOrSkip(tessellator,
                Iris.getPipelineManager().getPipeline().map(WorldRenderingPipeline::shouldRenderMoon).orElse(true));
    }

    // ------------------------------------------------------------------
    // 2026-10-31 — the rest of the 1.12.2 sky is not just the gradient dome.
    // After the moon quad, renderSky still draws the vanilla stars, the
    // conditional black funnel and the unconditional "sky ground" plane
    // (glSkyList2, translated to world y = getHorizon() = 63). Nothing resets
    // the MOON phase or the textured inputs set by the sun/moon redirects, so
    // all of that geometry was routed to gbuffers_skytextured: Complementary
    // and BSL only paint the sun/moon there, Sildur's writes zero — the
    // horizon plane came out black in every pack. Modern Iris sets STARS for
    // the star draw and VOID for the dark disc, and its sky render pipeline is
    // always SKY_BASIC. Same routing here.
    // ------------------------------------------------------------------

    @Unique
    private static void iris$setSkyPhase(WorldRenderingPhase phase) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> {
            pipeline.setInputs(new InputAvailability(false, false, false));
            pipeline.setPhase(phase);
        });
    }

    // Sunrise/sunset fan (Tessellator.draw #0, conditional on afloat != null).
    @Inject(method = "renderSky(FI)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/Tessellator;draw()V", ordinal = 0),
            require = 1)
    private void iris$beginSunset(float partialTicks, int pass, CallbackInfo ci) {
        iris$setSkyPhase(WorldRenderingPhase.SUNSET);
    }

    // Stars (VertexBuffer.drawArrays #1 = starVBO). SkyBasic discards the
    // vanilla star geometry by glColor and draws the pack's own stars.
    @Inject(method = "renderSky(FI)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/vertex/VertexBuffer;drawArrays(I)V", ordinal = 1),
            require = 1)
    private void iris$beginStars(float partialTicks, int pass, CallbackInfo ci) {
        iris$setSkyPhase(WorldRenderingPhase.STARS);
    }

    // Conditional sky2 plane (VertexBuffer.drawArrays #2, only when the eyes
    // are below the horizon). The black funnel box that follows it in the same
    // d3 < 0 branch keeps this VOID phase; its Tessellator.draw syncs itself.
    @Inject(method = "renderSky(FI)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/vertex/VertexBuffer;drawArrays(I)V", ordinal = 2),
            require = 1)
    private void iris$beginVoidPlane(float partialTicks, int pass, CallbackInfo ci) {
        iris$setSkyPhase(WorldRenderingPhase.VOID);
    }

    // Unconditional sky2 plane at world y = getHorizon() (GlStateManager.callList
    // #3). This draw does not pass through GlStateManager.glDrawArrays, so the
    // syncProgram hook in MixinGlStateManager never runs for it: bind the
    // sky-basic pass explicitly or it keeps the MOON/SkyTextured program.
    @Inject(method = "renderSky(FI)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;callList(I)V", ordinal = 3),
            require = 1)
    private void iris$beginVoidPlaneList(float partialTicks, int pass, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> {
            pipeline.setInputs(new InputAvailability(false, false, false));
            pipeline.setPhase(WorldRenderingPhase.VOID);
            pipeline.syncProgram();
        });
    }
}
