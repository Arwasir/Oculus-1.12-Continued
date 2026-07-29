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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

@Mixin(value = ChunkRenderRebuildTask.class, remap = false)
public class MixinChunkRenderRebuildTask {
    @Inject(method = "performBuild", at = @At(value = "INVOKE",
            target = "Lme/jellysquid/mods/sodium/client/render/chunk/compile/ChunkBuildBuffers;setRenderOffset(III)V"),
            locals = LocalCapture.CAPTURE_FAILHARD, require = 0)
    private void iris$setLocalPos(ChunkRenderCacheLocal cache, ChunkBuildBuffers buffers, CancellationSource cancellationSource, CallbackInfoReturnable<ChunkBuildResult<?>> cir, int relX, int relY, int relZ) {
        if (buffers instanceof ChunkBuildBuffersExt) {
            ((ChunkBuildBuffersExt) buffers).iris$setLocalPos(relX, relY, relZ);
        }
    }

    @Inject(method = "performBuild", at = @At(value = "INVOKE", target = "Lme/jellysquid/mods/sodium/client/util/MathUtil;hashPos(Lnet/minecraft/util/math/BlockPos;)J"), locals = LocalCapture.CAPTURE_FAILHARD, require = 0)
    private void iris$wrapGetBlockLayer() {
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
