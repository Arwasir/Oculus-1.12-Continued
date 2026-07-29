package net.coderbot.iris.compat.sodium.wrapper.math;

import java.nio.FloatBuffer;

public class Matrix4f {
    private final net.coderbot.iris.vendored.joml.Matrix4f delegate;

    public Matrix4f() {
        this.delegate = new net.coderbot.iris.vendored.joml.Matrix4f().identity();
    }

    public Matrix4f(Matrix4f other) {
        this.delegate = new net.coderbot.iris.vendored.joml.Matrix4f(other.delegate);
    }

    private Matrix4f(net.coderbot.iris.vendored.joml.Matrix4f delegate) {
        this.delegate = delegate;
    }

    public Matrix4f setIdentity() {
        delegate.identity();
        return this;
    }

    public Matrix4f copy() {
        return new Matrix4f(new net.coderbot.iris.vendored.joml.Matrix4f(delegate));
    }

    public Matrix4f multiply(Matrix4f other) {
        delegate.mul(other.delegate);
        return this;
    }

    public boolean invert() {
        float det = delegate.determinant();
        if (det == 0.0f) return false;
        delegate.invert();
        return true;
    }

    public void transpose() {
        delegate.transpose();
    }

    public float determinant() {
        return delegate.determinant();
    }

    public void store(FloatBuffer buf) {
        delegate.get(buf);
    }

    public net.coderbot.iris.vendored.joml.Matrix4f getDelegate() {
        return delegate;
    }

    public static Matrix4f createTranslateMatrix(float x, float y, float z) {
        Matrix4f m = new Matrix4f();
        m.delegate.setTranslation(x, y, z);
        return m;
    }

    public static Matrix4f createScaleMatrix(float x, float y, float z) {
        Matrix4f m = new Matrix4f();
        m.delegate.scale(x, y, z);
        return m;
    }
}
