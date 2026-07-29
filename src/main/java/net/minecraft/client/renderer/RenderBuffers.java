package net.minecraft.client.renderer;

public class RenderBuffers {
    private final MultiBufferSource.BufferSource bufferSource;

    public RenderBuffers() {
        this.bufferSource = new BufferSourceImpl();
    }

    public MultiBufferSource.BufferSource bufferSource() {
        return bufferSource;
    }

    public MultiBufferSource.BufferSource crumblingBufferSource() {
        return bufferSource;
    }

    private static class BufferSourceImpl extends MultiBufferSource.BufferSource {
        private final Tessellator tessellator = new Tessellator(0);

        public BufferSourceImpl() {
            super(new BufferBuilder(0));
        }

        @Override
        public BufferBuilder getBuffer(RenderType renderType) {
            return tessellator.getBuffer();
        }

        @Override
        public void endBatch() {
            tessellator.draw();
        }

        @Override
        public void endBatch(RenderType renderType) {
            tessellator.draw();
        }
    }
}
