package net.coderbot.iris.compat.sodium.mixin.block_id;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import me.jellysquid.mods.sodium.client.model.vertex.VertexSink;
import me.jellysquid.mods.sodium.client.model.vertex.buffer.VertexBufferView;
import me.jellysquid.mods.sodium.client.model.vertex.type.ChunkVertexType;
import me.jellysquid.mods.sodium.client.render.chunk.compile.ChunkBuildBuffers;
import me.jellysquid.mods.sodium.client.render.chunk.passes.BlockRenderPassManager;
import net.coderbot.iris.Iris;
import net.coderbot.iris.block_rendering.BlockRenderingSettings;
import net.coderbot.iris.compat.sodium.impl.block_context.BlockContextHolder;
import net.coderbot.iris.compat.sodium.impl.block_context.ChunkBuildBuffersExt;
import net.coderbot.iris.compat.sodium.impl.block_context.ContextAwareVertexWriter;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Associates the block context holder with the chunk build buffers, allowing {@link MixinChunkRenderRebuildTask} to pass
 * data to {@link ContextAwareVertexWriter}.
 */
@Mixin(ChunkBuildBuffers.class)
public class MixinChunkBuildBuffers implements ChunkBuildBuffersExt {
    @Unique
    private BlockContextHolder contextHolder;

    // TEMPORARY probe (remove after the material-id fix is validated in-client; cleanup entry in
    // docs/agent-handoff.md). One shot per JVM so a busy chunk-build worker cannot spam the log.
    @Unique
    private static final AtomicBoolean iris$loggedWaterMaterial = new AtomicBoolean();

    @Inject(method = "<init>", at = @At("RETURN"), remap = false)
    private void iris$onConstruct(ChunkVertexType vertexType, BlockRenderPassManager renderPassManager, CallbackInfo ci) {
        Object2IntMap<IBlockState> blockStateIds = BlockRenderingSettings.INSTANCE.getBlockStateIds();

        if (blockStateIds != null) {
            this.contextHolder = new BlockContextHolder(blockStateIds);
        } else {
            this.contextHolder = new BlockContextHolder();
        }
    }

    @Redirect(method = "init", remap = false, at = @At(value = "INVOKE",
            target = "me/jellysquid/mods/sodium/client/model/vertex/type/ChunkVertexType.createBufferWriter(" +
                    "Lme/jellysquid/mods/sodium/client/model/vertex/buffer/VertexBufferView;" +
                    "Z" +
                    ")Lme/jellysquid/mods/sodium/client/model/vertex/VertexSink;", remap = false))
    private VertexSink iris$redirectWriterCreation(ChunkVertexType vertexType,
                                                   VertexBufferView buffer, boolean direct) {
        VertexSink sink = vertexType.createBufferWriter(buffer, direct);

        if (sink instanceof ContextAwareVertexWriter) {
            ((ContextAwareVertexWriter) sink).iris$setContextHolder(contextHolder);
        }

        return sink;
    }

    @Override
    public void iris$setLocalPos(int localPosX, int localPosY, int localPosZ) {
        this.contextHolder.setLocalPos(localPosX, localPosY, localPosZ);
    }

    @Override
    public void iris$setMaterialId(IBlockState state, short renderType, byte lightValue) {
        this.contextHolder.set(state, renderType, lightValue);

        // TEMPORARY probe: proves the redirects in MixinChunkRenderRebuildTask reach the vertex
        // context and that block.properties mapped water to 32000. If this never fires, the
        // material path is dead again; if blockId != 32000, the id map/state is wrong.
        if ((state.getBlock() == Blocks.WATER || state.getBlock() == Blocks.FLOWING_WATER)
                && iris$loggedWaterMaterial.compareAndSet(false, true)) {
            Iris.logger.info("[MATID] water state={} passedRenderType={} blockId={} storedRenderType={}",
                    state, renderType, this.contextHolder.blockId, this.contextHolder.renderType);
        }
    }

    @Override
    public void iris$resetBlockContext() {
        this.contextHolder.reset();
    }
}
