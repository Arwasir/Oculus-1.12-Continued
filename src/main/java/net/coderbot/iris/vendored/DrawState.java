package net.coderbot.iris.vendored;

import net.minecraft.client.renderer.vertex.VertexFormat;

public class DrawState {
    private final VertexFormat format;
    private final int vertexCount;
    private final int drawMode;

    public DrawState(VertexFormat format, int vertexCount, int drawMode) {
        this.format = format;
        this.vertexCount = vertexCount;
        this.drawMode = drawMode;
    }

    public VertexFormat format() {
        return format;
    }

    public int vertexCount() {
        return vertexCount;
    }

    public int drawMode() {
        return drawMode;
    }
}
