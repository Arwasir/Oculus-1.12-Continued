package net.coderbot.iris.compat.sodium.mixin.block_id;

import me.jellysquid.mods.sodium.client.render.chunk.compile.ChunkBuildBuffers;
import me.jellysquid.mods.sodium.client.render.chunk.compile.ChunkBuildResult;
import me.jellysquid.mods.sodium.client.render.chunk.tasks.ChunkRenderRebuildTask;
import me.jellysquid.mods.sodium.client.render.pipeline.context.ChunkRenderCacheLocal;
import me.jellysquid.mods.sodium.client.util.task.CancellationSource;
import net.coderbot.iris.compat.sodium.impl.block_context.ChunkBuildBuffersExt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ChunkRenderRebuildTask.class, remap = false)
public class MixinChunkRenderRebuildTask {
    /**
     * The arguments of ChunkBuildBuffers.setRenderOffset are the block's local position within the chunk
     * section (pos.getX() - offset.getX(), ...), i.e. the exact values Iris captures via LocalCapture in 1.16.
     * LocalCapture is unusable on this port: Relictium's performBuild declares renderData/occluder/bounds
     * before the relX/relY/relZ loop counters, so the first LVT slots are objects and Mixin 0.8 throws
     * "LVT in performBuild has incompatible changes" (Expected [I, I, I], Found
     * [ChunkRenderData$Builder, VisGraph, ChunkRenderBounds$Builder]) even with require = 0.
     * A @Redirect sidesteps the LVT entirely.
     */
    @Redirect(method = "performBuild", remap = false,
            at = @At(value = "INVOKE",
                    target = "Lme/jellysquid/mods/sodium/client/render/chunk/compile/ChunkBuildBuffers;setRenderOffset(III)V",
                    remap = false),
            require = 0)
    private void iris$setLocalPos(ChunkBuildBuffers buffers, int localX, int localY, int localZ) {
        if (buffers instanceof ChunkBuildBuffersExt) {
            ((ChunkBuildBuffersExt) buffers).iris$setLocalPos(localX, localY, localZ);
        }

        buffers.setRenderOffset(localX, localY, localZ);
    }

    @Inject(method = "performBuild",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/block/Block;hasTileEntity(Lnet/minecraft/block/state/IBlockState;)Z"),
            require = 0)
    private void iris$resetContext(ChunkRenderCacheLocal cache, ChunkBuildBuffers buffers,
                                   CancellationSource cancellationSource, CallbackInfoReturnable<ChunkBuildResult<?>> cir) {
        if (buffers instanceof ChunkBuildBuffersExt) {
            ((ChunkBuildBuffersExt) buffers).iris$resetBlockContext();
        }
    }
}
