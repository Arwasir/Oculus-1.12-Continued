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
        private boolean bufferAcquired;

        public BufferSourceImpl() {
            super(new BufferBuilder(0));
        }

        @Override
        public BufferBuilder getBuffer(RenderType renderType) {
            // The only route through which anything can reach this source's Tessellator.
            this.bufferAcquired = true;
            return tessellator.getBuffer();
        }

        @Override
        public void endBatch() {
            // 1.12.2 port: the shadow pass calls endBatch() unconditionally at the end of its
            // entity stage (ShadowRenderer.renderShadows), and nothing in the 1.12.2 port writes
            // through MultiBufferSource, so Tessellator.draw() would run on an unopened buffer and
            // BufferBuilder.finishDrawing() would throw IllegalStateException("Not building!").
            // Flush only when the buffer was actually handed out.
            if (this.bufferAcquired) {
                this.bufferAcquired = false;
                tessellator.draw();
            }
        }

        @Override
        public void endBatch(RenderType renderType) {
            if (this.bufferAcquired) {
                this.bufferAcquired = false;
                tessellator.draw();
            }
        }
    }
}
