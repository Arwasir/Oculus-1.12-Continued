package net.minecraft.client.renderer;

import net.minecraft.client.renderer.vertex.VertexFormat;

import java.util.Optional;

public class RenderType {
    public static final RenderType SOLID = new RenderType("solid");
    public static final RenderType CUTOUT = new RenderType("cutout");
    public static final RenderType CUTOUT_MIPPED = new RenderType("cutout_mipped");
    public static final RenderType TRANSLUCENT = new RenderType("translucent");
    public static final RenderType TRIPWIRE = new RenderType("tripwire");

    protected final String name;
    protected VertexFormat format;
    protected int drawMode;
    protected int bufferSize;
    protected boolean hasCrumbling;
    protected boolean sortOnUpload;
    protected Runnable startAction;
    protected Runnable endAction;
    protected RenderType outline;
    protected boolean isOutline;

    protected RenderType(String name) {
        this.name = name;
        this.sortOnUpload = false;
        this.format = new VertexFormat();
        this.drawMode = 7;
        this.bufferSize = 0;
        this.hasCrumbling = false;
        this.startAction = null;
        this.endAction = null;
        this.outline = null;
        this.isOutline = false;
    }

    protected RenderType(String name, VertexFormat format, int drawMode, int bufferSize,
                         boolean hasCrumbling, boolean sortOnUpload, Runnable startAction, Runnable endAction) {
        this.name = name;
        this.format = format;
        this.drawMode = drawMode;
        this.bufferSize = bufferSize;
        this.hasCrumbling = hasCrumbling;
        this.sortOnUpload = sortOnUpload;
        this.startAction = startAction;
        this.endAction = endAction;
        this.outline = null;
        this.isOutline = false;
    }

    public String toString() { return this.name; }
    public String getName() { return this.name; }
    public int mode() { return drawMode; }
    public VertexFormat format() { return format; }
    public int bufferSize() { return bufferSize; }
    public boolean affectsCrumbling() { return hasCrumbling; }
    public void setupRenderState() { if (startAction != null) startAction.run(); }
    public void clearRenderState() { if (endAction != null) endAction.run(); }
    public Optional<RenderType> outline() { return Optional.ofNullable(outline); }
    public boolean isOutline() { return isOutline; }

    public static RenderType solid() { return SOLID; }
    public static RenderType cutout() { return CUTOUT; }
    public static RenderType cutoutMipped() { return CUTOUT_MIPPED; }
    public static RenderType translucent() { return TRANSLUCENT; }
    public static RenderType tripwire() { return TRIPWIRE; }

    public static RenderType entitySolid(net.minecraft.util.ResourceLocation texture) {
        return SOLID;
    }

    public void end(BufferBuilder buffer, int mode, int vertexCount, int stride) {
        buffer.finishDrawing();
    }

    public static class CompositeRenderType extends RenderType {
        private final CompositeState state;

        public CompositeRenderType(String name, VertexFormat format, int drawMode, int bufferSize,
                                   boolean hasCrumbling, boolean sortOnUpload, CompositeState state) {
            super(name, format, drawMode, bufferSize, hasCrumbling, sortOnUpload, () -> {}, () -> {});
            this.state = state;
        }

        public CompositeState getState() { return state; }
    }

    public static class CompositeState {
        private final RenderStateShard.TransparencyStateShard transparencyState;

        private CompositeState(RenderStateShard.TransparencyStateShard transparencyState) {
            this.transparencyState = transparencyState;
        }

        public RenderStateShard.TransparencyStateShard getTransparencyState() { return transparencyState; }

        public static class CompositeStateBuilder {
            private RenderStateShard.TransparencyStateShard transparencyState;

            public CompositeStateBuilder setTransparencyState(RenderStateShard.TransparencyStateShard state) {
                this.transparencyState = state;
                return this;
            }

            public CompositeState build() {
                return new CompositeState(transparencyState);
            }
        }
    }
}
