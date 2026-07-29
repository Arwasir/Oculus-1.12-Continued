package net.coderbot.iris.vertices;

import net.minecraft.client.renderer.vertex.VertexFormat;
import net.coderbot.iris.vendored.joml.Vector3f;
import net.irisshaders.iris.api.v0.IrisTextVertexSink;

import java.nio.ByteBuffer;
import java.util.function.IntFunction;

public class IrisTextVertexSinkImpl implements IrisTextVertexSink {
    private static final int STRIDE = IrisVertexFormats.TERRAIN.getSize();
    static VertexFormat format = IrisVertexFormats.TERRAIN;
    private final ByteBuffer buffer;
    private final TextQuadView quad = new TextQuadView();
    private final Vector3f saveNormal = new Vector3f();
    private int vertexCount;
    private int bufferOffset;
    private float uSum;
    private float vSum;

    public IrisTextVertexSinkImpl(int maxQuadCount, IntFunction<ByteBuffer> buffer) {
        this.buffer = buffer.apply(format.getSize() * 4 * maxQuadCount);
        this.bufferOffset = 0;
    }

    @Override
    public VertexFormat getUnderlyingVertexFormat() {
        return format;
    }

    @Override
    public ByteBuffer getUnderlyingByteBuffer() {
        return buffer;
    }

    @Override
    public void quad(float minX, float minY, float maxX, float maxY, float z, int color, float minU, float minV, float maxU, float maxV, int light) {
        vertex(minX, minY, z, color, minU, minV, light);
        vertex(minX, maxY, z, color, minU, maxV, light);
        vertex(maxX, maxY, z, color, maxU, maxV, light);
        vertex(maxX, minY, z, color, maxU, minV, light);
    }

    private void vertex(float x, float y, float z, int color, float u, float v, int light) {
        vertexCount++;
        uSum += u;
        vSum += v;

        int i = bufferOffset;

        buffer.putFloat(i, x);
        buffer.putFloat(i + 4, y);
        buffer.putFloat(i + 8, z);
        buffer.putInt(i + 12, color);
        buffer.putFloat(i + 16, u);
        buffer.putFloat(i + 20, v);
        buffer.putInt(i + 24, light);

        if (vertexCount == 4) {
            // TODO: compute this at the head of quad()
            vertexCount = 0;
            uSum *= 0.25;
            vSum *= 0.25;
            quad.setup(buffer, bufferOffset, IrisVertexFormats.TERRAIN.getSize());

            NormalHelper.computeFaceNormal(saveNormal, quad);
            float normalX = saveNormal.x;
            float normalY = saveNormal.y;
            float normalZ = saveNormal.z;
            int normal = NormalHelper.packNormal(saveNormal, 0.0F);

            int tangent = NormalHelper.computeTangent(normalX, normalY, normalZ, quad);

            for (int vertex = 0; vertex < 4; vertex++) {
                buffer.putFloat(i + 36 - STRIDE * vertex, uSum);
                buffer.putFloat(i + 40 - STRIDE * vertex, vSum);
                buffer.putInt(i + 28 - STRIDE * vertex, normal);
                buffer.putInt(i + 44 - STRIDE * vertex, tangent);
            }

            uSum = 0;
            vSum = 0;
        }

        bufferOffset += STRIDE;
    }

    static class TextQuadView implements QuadView {
        ByteBuffer buffer;
        int writePointer;
        int stride;

        public TextQuadView() {
        }

        public void setup(ByteBuffer buffer, int writePointer, int stride) {
            this.buffer = buffer;
            this.writePointer = writePointer;
            this.stride = stride;
        }

        public float x(int index) {
            return buffer.getFloat(writePointer - stride * (3 - index));
        }

        public float y(int index) {
            return buffer.getFloat(writePointer + 4 - stride * (3 - index));
        }

        public float z(int index) {
            return buffer.getFloat(writePointer + 8 - stride * (3 - index));
        }

        public float u(int index) {
            return buffer.getFloat(writePointer + 16 - stride * (3 - index));
        }

        public float v(int index) {
            return buffer.getFloat(writePointer + 20 - stride * (3 - index));
        }
    }
}
