package net.coderbot.iris.compat.sodium.wrapper.math;

public class Vector3f {
    public static final Vector3f XP = new Vector3f(1, 0, 0);
    public static final Vector3f YP = new Vector3f(0, 1, 0);
    public static final Vector3f ZP = new Vector3f(0, 0, 1);

    private final float x, y, z;

    public Vector3f() { this(0, 0, 0); }

    public Vector3f(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public float x() { return x; }
    public float y() { return y; }
    public float z() { return z; }

    public Quaternion rotationDegrees(float degrees) {
        return new Quaternion(this, degrees);
    }
}
