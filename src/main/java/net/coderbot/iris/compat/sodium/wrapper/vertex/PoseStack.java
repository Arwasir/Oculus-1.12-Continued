package net.coderbot.iris.compat.sodium.wrapper.vertex;

import net.coderbot.iris.compat.sodium.wrapper.math.Matrix3f;
import net.coderbot.iris.compat.sodium.wrapper.math.Matrix4f;
import net.coderbot.iris.compat.sodium.wrapper.math.Quaternion;
import net.coderbot.iris.compat.sodium.wrapper.math.Vector3f;
import me.jellysquid.mods.sodium.client.util.math.MatrixStack;

public class PoseStack {
    private final MatrixStack delegate;

    public PoseStack() {
        this.delegate = new MatrixStack();
    }

    public void pushPose() {
        delegate.push();
    }

    public void popPose() {
        delegate.pop();
    }

    public Pose last() {
        return new Pose(delegate);
    }

    public void translate(double x, double y, double z) {
        delegate.translate(x, y, z);
    }

    /**
     * Resets the top of the stack in place.
     *
     * <p>{@link #last()}.{@link Pose#pose()} returns a <b>copy</b> of the entry (it repacks
     * Relictium's JOML into the vendored one), so calling {@code setIdentity()} or
     * {@code multiply()} on that copy is silently discarded. Anything that must change the stack
     * has to go through this class. Added 2026-11-11 for the shadow model-view, which was
     * measured with a translation column of exactly zero because of that trap.</p>
     */
    public void setIdentity() {
        delegate.peek().getModel().identity();
        delegate.peek().getNormal().identity();
    }

    public void scale(float x, float y, float z) {
        delegate.scale(x, y, z);
    }

    public void mulPose(Quaternion q) {
        Vector3f axis = q.getAxis();
        float degrees = q.getAngle();
        float radians = (float) Math.toRadians(degrees);
        if (axis.x() == 1) delegate.rotateX(radians);
        else if (axis.y() == 1) delegate.rotateY(radians);
        else if (axis.z() == 1) delegate.rotateZ(radians);
    }

    public MatrixStack getDelegate() {
        return delegate;
    }

    public static class Pose {
        private final MatrixStack.Entry entry;

        Pose(MatrixStack stack) {
            this.entry = stack.peek();
        }

        public Matrix4f pose() {
            Matrix4f wrapper = new Matrix4f();
            repack.joml.Matrix4f src = entry.getModel();
            net.coderbot.iris.vendored.joml.Matrix4f dst = wrapper.getDelegate();
            dst.m00(src.m00()).m01(src.m01()).m02(src.m02()).m03(src.m03());
            dst.m10(src.m10()).m11(src.m11()).m12(src.m12()).m13(src.m13());
            dst.m20(src.m20()).m21(src.m21()).m22(src.m22()).m23(src.m23());
            dst.m30(src.m30()).m31(src.m31()).m32(src.m32()).m33(src.m33());
            return wrapper;
        }

        public Matrix3f normal() {
            Matrix3f wrapper = new Matrix3f();
            repack.joml.Matrix3f src = entry.getNormal();
            net.coderbot.iris.vendored.joml.Matrix3f dst = wrapper.getDelegate();
            dst.m00(src.m00()).m01(src.m01()).m02(src.m02());
            dst.m10(src.m10()).m11(src.m11()).m12(src.m12());
            dst.m20(src.m20()).m21(src.m21()).m22(src.m22());
            return wrapper;
        }
    }
}
