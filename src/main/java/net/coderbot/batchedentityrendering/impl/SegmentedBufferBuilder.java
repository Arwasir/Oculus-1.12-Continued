package net.coderbot.batchedentityrendering.impl;

import net.minecraft.client.renderer.BufferBuilder;
import net.coderbot.batchedentityrendering.mixin.RenderTypeAccessor;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.coderbot.iris.vendored.DrawState;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class SegmentedBufferBuilder extends MultiBufferSource implements MemoryTrackingBuffer {
    private final BufferBuilder buffer;
    private final List<RenderType> usedTypes;
    private final List<BufferBuilder.State> savedStates;
    private RenderType currentType;

    public SegmentedBufferBuilder() {
        this.buffer = new BufferBuilder(512 * 1024);
        this.usedTypes = new ArrayList<>(256);
        this.savedStates = new ArrayList<>(256);
        this.currentType = null;
    }

    private static boolean shouldSortOnUpload(RenderType type) {
        return ((RenderTypeAccessor) type).shouldSortOnUpload();
    }

    @Override
    public BufferBuilder getBuffer(RenderType renderType) {
        if (!Objects.equals(currentType, renderType)) {
            if (currentType != null) {
                if (shouldSortOnUpload(currentType)) {
                    buffer.sortVertexData(0, 0, 0);
                }

                savedStates.add(buffer.getVertexState());
                usedTypes.add(currentType);
            }

            buffer.begin(renderType.mode(), renderType.format());

            currentType = renderType;
        }

        if (RenderTypeUtil.isTriangleStripDrawMode(currentType)) {
            ((BufferBuilderExt) buffer).splitStrip();
        }

        return buffer;
    }

    public List<BufferSegment> getSegments() {
        if (currentType == null) {
            return Collections.emptyList();
        }

        if (shouldSortOnUpload(currentType)) {
            buffer.sortVertexData(0, 0, 0);
        }

        savedStates.add(buffer.getVertexState());
        usedTypes.add(currentType);
        currentType = null;

        List<BufferSegment> segments = new ArrayList<>(usedTypes.size());

        for (int i = 0; i < usedTypes.size(); i++) {
            BufferBuilder.State state = savedStates.get(i);
            int[] rawBuffer = state.getRawBuffer();
            VertexFormat format = state.getVertexFormat();
            RenderType type = usedTypes.get(i);

            ByteBuffer slice = ByteBuffer.allocate(rawBuffer.length * 4).order(ByteOrder.nativeOrder());
            slice.asIntBuffer().put(rawBuffer);
            slice.flip();

            int vertexCount = rawBuffer.length / format.getIntegerSize();
            DrawState drawState = new DrawState(format, vertexCount, type.mode());
            segments.add(new BufferSegment(slice, drawState, type));
        }

        savedStates.clear();
        usedTypes.clear();

        return segments;
    }

    @Override
    public int getAllocatedSize() {
        return ((MemoryTrackingBuffer) buffer).getAllocatedSize();
    }

    @Override
    public int getUsedSize() {
        return ((MemoryTrackingBuffer) buffer).getUsedSize();
    }
}
