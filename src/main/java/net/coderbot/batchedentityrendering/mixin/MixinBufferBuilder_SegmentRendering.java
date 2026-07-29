package net.coderbot.batchedentityrendering.mixin;

import net.coderbot.batchedentityrendering.impl.BufferBuilderExt;
import net.coderbot.iris.vendored.DrawState;
import net.minecraft.client.renderer.BufferBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.nio.ByteBuffer;

@Mixin(BufferBuilder.class)
public class MixinBufferBuilder_SegmentRendering implements BufferBuilderExt {
    @Unique
    private ByteBuffer iris$cachedBuffer;

    @Override
    public void setupBufferSlice(ByteBuffer buffer, DrawState drawState) {
        this.iris$cachedBuffer = buffer;
    }

    @Override
    public void teardownBufferSlice() {
        this.iris$cachedBuffer = null;
    }

    @Override
    public void splitStrip() {
    }
}
