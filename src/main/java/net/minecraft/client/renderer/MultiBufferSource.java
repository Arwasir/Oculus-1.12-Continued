package net.minecraft.client.renderer;

import java.util.Collections;
import java.util.Map;

public class MultiBufferSource {
    public BufferBuilder getBuffer(RenderType renderType) {
        return null;
    }

    public void endBatch() {
    }

    public void endBatch(RenderType renderType) {
    }

    public static class BufferSource extends MultiBufferSource {
        private final BufferBuilder builder;

        public BufferSource(BufferBuilder builder) {
            this.builder = builder;
        }

        public BufferSource(BufferBuilder builder, Map<?, ?> fixedBuffers) {
            this.builder = builder;
        }

        @Override
        public BufferBuilder getBuffer(RenderType renderType) {
            return builder;
        }

        @Override
        public void endBatch() {
        }

        @Override
        public void endBatch(RenderType renderType) {
        }
    }
}
