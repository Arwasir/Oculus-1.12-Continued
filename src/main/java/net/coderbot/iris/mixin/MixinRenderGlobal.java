package net.coderbot.iris.mixin;

import net.coderbot.iris.Iris;
import net.coderbot.iris.pipeline.WorldRenderingPhase;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.coderbot.iris.shadows.ShadowRenderingState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderGlobal.class)
public class MixinRenderGlobal {
    @Inject(method = "renderBlockLayer(Lnet/minecraft/util/BlockRenderLayer;DILnet/minecraft/entity/Entity;)I",
            at = @At("HEAD"), require = 0)
    private void iris$beginTerrainLayer(BlockRenderLayer layer, double partialTicks, int pass, Entity entity,
                                        CallbackInfoReturnable<Integer> cir) {
        // The shadow pass draws these very layers too (RenderGlobalLevelRenderer.renderChunkLayer ->
        // RenderGlobal.renderBlockLayer). Without this gate the TRANSLUCENT shadow layer would
        // re-run beginHand()/beginTranslucents() mid-shadow-pass: copyPreHandDepth()/
        // copyPreTranslucentDepth() would copy the wrong depth into depthtex1/depthtex2 before the
        // main pass has even rendered its opaque terrain for this frame, and the phase would be
        // clobbered. Upstream (and the fork) gate every main-pass hook the same way.
        if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
            return;
        }

        WorldRenderingPhase phase;
        switch (layer) {
            case SOLID:
                phase = WorldRenderingPhase.TERRAIN_SOLID;
                break;
            case CUTOUT_MIPPED:
                phase = WorldRenderingPhase.TERRAIN_CUTOUT_MIPPED;
                break;
            case CUTOUT:
                phase = WorldRenderingPhase.TERRAIN_CUTOUT;
                break;
            case TRANSLUCENT:
                // beginTranslucents() must run right before the translucent terrain layer: the
                // deferred pass (deferredRenderer.renderAll -> deferred1.glsl for Complementary)
                // needs the opaque depth, and copyPreTranslucentDepth() populates depthtex1.
                //
                // beginHand() deliberately does NOT run here. In 1.12.2 the hand is rendered
                // after the translucent layer and after the pass-1 entity pass (see
                // EntityRenderer.renderWorldPass), so copying depthtex2 at this point made it
                // identical to depthtex1 (both "without translucents"). The actual hand hook in
                // MixinItemInHandRenderer calls beginHand() immediately before HAND_SOLID.
                Iris.getPipelineManager().getPipeline().ifPresent(WorldRenderingPipeline::beginTranslucents);
                phase = WorldRenderingPhase.TERRAIN_TRANSLUCENT;
                break;
            default:
                phase = WorldRenderingPhase.TERRAIN_SOLID;
                break;
        }
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> pipeline.setPhase(phase));
    }

    @Inject(method = "renderBlockLayer(Lnet/minecraft/util/BlockRenderLayer;DILnet/minecraft/entity/Entity;)I",
            at = @At("RETURN"), require = 0)
    private void iris$endTerrainLayer(BlockRenderLayer layer, double partialTicks, int pass, Entity entity,
                                      CallbackInfoReturnable<Integer> cir) {
        // Shadow-pass gate, see iris$beginTerrainLayer: the post-translucent stage (and the
        // TEMPORARY debugPostTranslucent readback) must not fire for the shadow pass's
        // TRANSLUCENT layer.
        if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
            return;
        }

        // Restored from the build-2156 reference: only after the TRANSLUCENT layer,
        // notify the pipeline that the post-translucent stage is complete (debug hook).
        if (layer == BlockRenderLayer.TRANSLUCENT) {
            Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> pipeline.debugPostTranslucent());
        }

        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> pipeline.setPhase(WorldRenderingPhase.NONE));
    }

    // Restored from the build-2156 reference: entity-phase bookkeeping around the
    // vanilla entity render loop (RenderGlobal.renderEntities).
    @Inject(method = "renderEntities(Lnet/minecraft/entity/Entity;Lnet/minecraft/client/renderer/culling/ICamera;F)V",
            at = @At("HEAD"), require = 1)
    private void iris$beginEntities(Entity renderViewEntity, ICamera camera, float partialTicks, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> pipeline.setPhase(WorldRenderingPhase.ENTITIES));
    }

    @Inject(method = "renderEntities(Lnet/minecraft/entity/Entity;Lnet/minecraft/client/renderer/culling/ICamera;F)V",
            at = @At("RETURN"), require = 1)
    private void iris$endEntities(Entity renderViewEntity, ICamera camera, float partialTicks, CallbackInfo ci) {
        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> pipeline.setPhase(WorldRenderingPhase.NONE));
    }

    // TEMPORARY 2026-10-23 (parity fix, unverified in-client): upstream Iris
    // applies the pack's sunPathRotation to the visible celestial/sky transform,
    // not only to sunPosition/moonPosition and the shadow matrix. In 1.12.2 the
    // sun/moon/star matrix is pushMatrix -> rotate(-90, Y) -> rotate(celestialAngle
    // * 360, X); the celestial rotate is the fifth GlStateManager.rotate call in
    // renderSky (ordinal 4), verified against the 1.12.2 decompile. Insert Rz(path)
    // between the two so the transform matches CelestialUniforms' Ry(-90) * Rz(path)
    // * Rx(angle) order. The port skips the vanilla sun/moon quads, so in practice
    // this rotates the vanilla star geometry; BSL draws its own sun/moon from sunVec
    // and is not moved by this matrix.
    @Unique
    private static boolean iris$loggedSkyPath;

    @Inject(method = "renderSky(FI)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/GlStateManager;rotate(FFFF)V",
                    ordinal = 4,
                    shift = At.Shift.BEFORE),
            require = 0)
    private void iris$applySunPathRotation(float partialTicks, int pass, CallbackInfo ci) {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();

        if (pipeline == null) {
            return;
        }

        float sunPathRotation = pipeline.getSunPathRotation();

        if (sunPathRotation != 0.0F) {
            GlStateManager.rotate(sunPathRotation, 0.0F, 0.0F, 1.0F);
        }

        if (!iris$loggedSkyPath) {
            iris$loggedSkyPath = true;
            Iris.logger.info("[SKYPATH] applied sunPathRotation={}", sunPathRotation);
        }
    }
}
