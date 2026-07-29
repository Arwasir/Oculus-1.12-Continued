package net.coderbot.iris.compat.sodium.wrapper.math;

public class Matrix3f {
    private final net.coderbot.iris.vendored.joml.Matrix3f delegate;

    public Matrix3f() {
        this.delegate = new net.coderbot.iris.vendored.joml.Matrix3f().identity();
    }

    public Matrix3f setIdentity() {
        delegate.identity();
        return this;
    }

    public net.coderbot.iris.vendored.joml.Matrix3f getDelegate() {
        return delegate;
    }
}
