package net.coderbot.iris.compat.sodium.wrapper.math;

import net.coderbot.iris.shadows.Matrix4fAccess;

import java.nio.FloatBuffer;

public class Matrix4f implements Matrix4fAccess {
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

    // Matrix4fAccess (net.coderbot.iris.shadows) implementation. This used to be provided by a
    // duck-typing mixin on this class (mixin.math.MixinMatrix4f), which could never apply once
    // the wrapper became delegate-based: it shadowed m00..m33 fields that no longer exist, and
    // it was never registered in any mixin config. The first real shadow-pass execution crashed
    // with ClassCastException at ShadowRenderer:517 because of it. Implemented directly here.

    /**
     * Sets the values of this matrix from a column-major (OpenGL) array. The vendored joml's
     * {@code set(float[])} reads exactly that layout.
     */
    @Override
    public void copyFromArray(float[] m) {
        if (m.length != 16) {
            return;
        }

        delegate.set(m);
    }

    @Override
    public float[] copyIntoArray() {
        return delegate.get(new float[16]);
    }

    @Override
    public net.coderbot.iris.vendored.joml.Matrix4f convertToJOML() {
        // Upstream returns a fresh JOML matrix (callers may mutate it).
        return new net.coderbot.iris.vendored.joml.Matrix4f(delegate);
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

    /**
     * Wraps a 4x4 column-major matrix (OpenGL convention, as returned by glGetFloatv) into a
     * Matrix4f. Used to capture the gbufferModelView/gbufferProjection matrices from the 1.12.2
     * fixed-function GL matrix stack (there is no MatrixStack in this version).
     */
    public static Matrix4f fromFloatBuffer(java.nio.FloatBuffer buf) {
        return new Matrix4f(new net.coderbot.iris.vendored.joml.Matrix4f().set(buf));
    }
}
