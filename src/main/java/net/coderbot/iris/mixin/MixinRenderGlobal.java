package net.coderbot.iris.mixin;

import net.coderbot.iris.Iris;
import net.coderbot.iris.pipeline.WorldRenderingPhase;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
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
                // 1.2.7 calls beginHand() + beginTranslucents() at the "translucent" profiler
                // constant, i.e. right before the translucent terrain layer. The port had no
                // equivalent hook: the deferred pass (deferredRenderer.renderAll -> deferred1.glsl
                // for Complementary) never ran, so deferred lighting buffers stayed cleared
                // (black screen), and copyPreTranslucentDepth()/copyPreHandDepth() never populated
                // depthtex1/depthtex2 (Sildur's volumetric clouds and reflections broken).
                Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> {
                    pipeline.beginHand();
                    pipeline.beginTranslucents();
                });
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
}
