package net.coderbot.iris.compat.sodium.wrapper.math;

public class Vector4f {
    private float x, y, z, w;

    public Vector4f() { this(0, 0, 0, 0); }

    public Vector4f(float x, float y, float z, float w) {
        this.x = x; this.y = y; this.z = z; this.w = w;
    }

    public float x() { return x; }
    public float y() { return y; }
    public float z() { return z; }
    public float w() { return w; }

    public void transform(Matrix4f matrix) {
        net.coderbot.iris.vendored.joml.Vector4f tmp = new net.coderbot.iris.vendored.joml.Vector4f(x, y, z, w);
        tmp.mul(matrix.getDelegate());
        this.x = tmp.x(); this.y = tmp.y(); this.z = tmp.z(); this.w = tmp.w();
    }
}
