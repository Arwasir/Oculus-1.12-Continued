package net.coderbot.iris.compat.sodium.wrapper.math;

public class Quaternion {
    private final Vector3f axis;
    private final float angle;

    public Quaternion(Vector3f axis, float angleDegrees) {
        this.axis = axis;
        this.angle = angleDegrees;
    }

    public Vector3f getAxis() { return axis; }
    public float getAngle() { return angle; }
}
