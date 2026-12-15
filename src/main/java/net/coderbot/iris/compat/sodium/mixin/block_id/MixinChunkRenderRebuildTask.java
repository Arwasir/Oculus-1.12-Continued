package net.coderbot.iris.compat.sodium.mixin.block_id;

import me.jellysquid.mods.sodium.client.render.chunk.compile.ChunkBuildBuffers;
import me.jellysquid.mods.sodium.client.render.chunk.compile.ChunkBuildResult;
import me.jellysquid.mods.sodium.client.render.chunk.compile.buffers.ChunkModelBuffers;
import me.jellysquid.mods.sodium.client.render.chunk.tasks.ChunkRenderRebuildTask;
import me.jellysquid.mods.sodium.client.render.pipeline.BlockRenderer;
import me.jellysquid.mods.sodium.client.render.pipeline.FluidRenderer;
import me.jellysquid.mods.sodium.client.render.pipeline.context.ChunkRenderCacheLocal;
import me.jellysquid.mods.sodium.client.util.task.CancellationSource;
import net.coderbot.iris.compat.sodium.impl.block_context.ChunkBuildBuffersExt;
import net.coderbot.iris.vertices.ExtendedDataHelper;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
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

    /**
     * Material ID for normal block models. This is the piece the port lost: nothing ever called
     * {@link ChunkBuildBuffersExt#iris$setMaterialId}, so {@code BlockContextHolder.blockId} stayed
     * -1 for every vertex and the pack's {@code mc_Entity.x} was always -1. That disabled every
     * material-specific branch in the pack: water waves/reflections ({@code mat == 32000}),
     * waving leaves, lava animation, emissive materials.
     *
     * <p>The call site passes {@code blockState.getExtendedState(...)}, not the raw state. For
     * water/lava (no extended-state override) it is the same state object as the one the pack's
     * block.properties id map was built from. Blocks that synthesize extra extended-state
     * properties may still map to -1; that is the pre-existing behaviour, not a regression.</p>
     *
     * <p>{@code require = 1}: if Relictium's call site changes, the build must fail loudly rather
     * than silently going back to material id -1.</p>
     */
    @Redirect(method = "performBuild", remap = false,
            at = @At(value = "INVOKE",
                    target = "Lme/jellysquid/mods/sodium/client/render/pipeline/BlockRenderer;renderModel(" +
                            "Lnet/minecraft/world/IBlockAccess;" +
                            "Lnet/minecraft/block/state/IBlockState;" +
                            "Lnet/minecraft/util/math/BlockPos;" +
                            "Lnet/minecraft/client/renderer/block/model/IBakedModel;" +
                            "Lme/jellysquid/mods/sodium/client/render/chunk/compile/buffers/ChunkModelBuffers;" +
                            "ZJ)Z",
                    remap = false),
            require = 1)
    private boolean iris$setMaterialIdForBlock(BlockRenderer renderer, IBlockAccess world, IBlockState state,
                                               BlockPos pos, IBakedModel model, ChunkModelBuffers modelBuffers,
                                               boolean cull, long seed, ChunkRenderCacheLocal cache,
                                               ChunkBuildBuffers buffers, CancellationSource cancellationSource) {
        ChunkBuildBuffersExt ext = buffers instanceof ChunkBuildBuffersExt
                ? (ChunkBuildBuffersExt) buffers : null;

        if (ext != null) {
            // The existing setRenderOffset redirect keeps the local position current; set it again
            // here because the finally-block reset below clears it after every render layer.
            ext.iris$setLocalPos(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
            // 1.12.2 has no BlockState#getLightEmission(); the equivalent is the block state's
            // light value (Forge's location-aware getter defaults to getLightValue()).
            ext.iris$setMaterialId(state, ExtendedDataHelper.BLOCK_RENDER_TYPE,
                    (byte) state.getLightValue(world, pos));
        }

        try {
            return renderer.renderModel(world, state, pos, model, modelBuffers, cull, seed);
        } finally {
            if (ext != null) {
                ext.iris$resetBlockContext();
            }
        }
    }

    /**
     * Material ID for fluids. Vanilla 1.12.2 renders water via {@code BlockLiquid}'s MODEL path,
     * so this FluidRenderer call is the one that must publish {@code block.32000=water
     * flowing_water} to the vertex writer. {@link ExtendedDataHelper#FLUID_RENDER_TYPE} is 1,
     * matching ShadersMod.
     */
    @Redirect(method = "performBuild", remap = false,
            at = @At(value = "INVOKE",
                    target = "Lme/jellysquid/mods/sodium/client/render/pipeline/FluidRenderer;render(" +
                            "Lnet/minecraft/world/IBlockAccess;" +
                            "Lnet/minecraft/block/state/IBlockState;" +
                            "Lnet/minecraft/util/math/BlockPos;" +
                            "Lme/jellysquid/mods/sodium/client/render/chunk/compile/buffers/ChunkModelBuffers;" +
                            ")Z",
                    remap = false),
            require = 1)
    private boolean iris$setMaterialIdForFluid(FluidRenderer renderer, IBlockAccess world, IBlockState state,
                                               BlockPos pos, ChunkModelBuffers modelBuffers,
                                               ChunkRenderCacheLocal cache, ChunkBuildBuffers buffers,
                                               CancellationSource cancellationSource) {
        ChunkBuildBuffersExt ext = buffers instanceof ChunkBuildBuffersExt
                ? (ChunkBuildBuffersExt) buffers : null;

        if (ext != null) {
            ext.iris$setLocalPos(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
            ext.iris$setMaterialId(state, ExtendedDataHelper.FLUID_RENDER_TYPE,
                    (byte) state.getLightValue(world, pos));
        }

        try {
            return renderer.render(world, state, pos, modelBuffers);
        } finally {
            if (ext != null) {
                ext.iris$resetBlockContext();
            }
        }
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
