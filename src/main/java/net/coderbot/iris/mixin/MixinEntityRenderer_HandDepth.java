package net.coderbot.iris.mixin;

import net.coderbot.iris.Iris;
import net.coderbot.iris.pipeline.HandRenderer;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.FloatBuffer;

/**
 * Compresses the first-person hand's depth by {@link HandRenderer#DEPTH} (0.125), the way Iris and
 * OptiFine do when a shaderpack is active.
 *
 * <p>Why this is required, and what breaks without it (2026-11-03):
 *
 * <p>1. <b>Depth testing against the world.</b> Vanilla's {@code renderWorldPass} used to do
 * {@code clear(GL_DEPTH_BUFFER_BIT)} immediately before {@code renderHand} (EntityRenderer:1491),
 * which guaranteed the hand drew over every world pixel regardless of its depth. That clear also
 * wiped our own {@code depthtex0} (the gbuffer framebuffer is still bound at that point), so the
 * port suppresses it while the deferred pipeline is rendering - see
 * {@code MixinLevelRenderer#iris$keepWorldDepthBeforeHand}. With the clear suppressed the hand's
 * real depth is compared against world depth, and uncompressed the hand at ~0.7 m writes
 * z ~= 0.9294, which loses to any world surface nearer than ~0.7 m. The result was world content
 * punching through the held item (torch), while the bare arm - closer to the camera - survived.
 * Iris avoids this by scaling the hand's clip-space z, so a hand at 0.7 m writes z ~= 0.5537:
 * nearer than any world surface beyond ~10 cm.
 *
 * <p>2. <b>The pack's reconstructed hand position.</b> {@code gbuffers_hand.glsl:100} computes
 * {@code screenPos.z = gl_FragCoord.z + 0.38} and rebuilds the view position with the WORLD
 * projection inverse. 0.38 is only meaningful against the compressed value: 0.5537 + 0.38 = 0.9337,
 * which reconstructs ~0.75 m - the hand's real distance. Uncompressed, 0.9294 + 0.38 = 1.3094 lies
 * beyond the far plane, the divide by w yields a point BEHIND the camera, and the pack's fog,
 * shadow lookup and held-light terms are all sampled from that garbage position - which is why the
 * held item's brightness changed as the view direction changed. Photon v1.4 corroborates the
 * convention from the other side: {@code include/global.glsl:263} does {@code depth *=
 * rcp(MC_HAND_DEPTH)} to undo exactly this compression, and identifies hand pixels with
 * {@code is_hand = depth < hand_depth} before doing so.
 *
 * <p>Implementation note: the scale must PRE-multiply the projection (z_ndc *= 0.125), i.e.
 * {@code P' = S * P}. Post-multiplying ({@code GlStateManager.scale} directly after
 * {@code gluPerspective}) would scale column 2 instead, which is a different matrix. So the
 * projection is read back into a matrix with no translation, and rebuilt as
 * {@code loadIdentity(); scale(1, 1, DEPTH); multMatrix(P)}. This also avoids depending on whether
 * LWJGL's {@code gluPerspective} loads or multiplies.
 */
@Mixin(EntityRenderer.class)
public class MixinEntityRenderer_HandDepth {
    private static final FloatBuffer PROJECTION = BufferUtils.createFloatBuffer(16);

    @Inject(method = "renderHand(FI)V",
            at = @At(value = "INVOKE",
                    target = "Lorg/lwjgl/util/glu/Project;gluPerspective(FFFF)V",
                    shift = At.Shift.AFTER),
            require = 1)
    private void iris$compressHandDepth(float partialTicks, int pass, CallbackInfo ci) {
        // Only while the deferred pipeline owns the world pass. FixedFunctionWorldRenderingPipeline
        // reports false, so the vanilla framebuffer path keeps vanilla's projection untouched.
        boolean levelRendering = Iris.getPipelineManager().getPipeline()
                .map(WorldRenderingPipeline::isLevelRendering)
                .orElse(false);

        if (!levelRendering) {
            return;
        }

        // renderHand: matrixMode(GL_PROJECTION), loadIdentity(), [anaglyph translate], gluPerspective.
        // The projection stack therefore holds exactly the hand perspective at this point.
        PROJECTION.clear();
        GlStateManager.getFloat(GL11.GL_PROJECTION_MATRIX, PROJECTION);
        // LWJGL 2's glGet*v writes at the current position; whether it also advances the position
        // has changed between builds. multMatrix requires remaining() >= 16 and would throw
        // IllegalArgumentException otherwise, so pin the window explicitly (same pattern as
        // ShadowRenderer, which rewinds its matrix buffer before multMatrix).
        PROJECTION.position(0).limit(16);

        // Rebuild as S * P. Scaling column 2 (a plain post-multiply) would instead alter the
        // coefficient of z in every output, which is not a uniform NDC scale.
        GlStateManager.loadIdentity();
        GlStateManager.scale(1.0F, 1.0F, HandRenderer.DEPTH);
        GlStateManager.multMatrix(PROJECTION);
    }
}
