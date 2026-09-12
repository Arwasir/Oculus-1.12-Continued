package net.coderbot.iris.uniforms;

import net.coderbot.iris.JomlConversions;
import net.coderbot.iris.gl.uniform.UniformHolder;
import net.coderbot.iris.vendored.joml.Vector3d;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;

import static net.coderbot.iris.gl.uniform.UniformUpdateFrequency.ONCE;
import static net.coderbot.iris.gl.uniform.UniformUpdateFrequency.PER_FRAME;

/**
 * @see <a href="https://github.com/IrisShaders/ShaderDoc/blob/master/uniforms.md#camera">Uniforms: Camera</a>
 */
public class CameraUniforms {
    private static final Minecraft client = Minecraft.getMinecraft();

    private CameraUniforms() {
    }

    public static void addCameraUniforms(UniformHolder uniforms, FrameUpdateNotifier notifier) {
        // 2026-09-13: UNIVAL proved cameraPosition=(0,0,0) in GL while skyColor (same
        // per-frame stage, direct supplier) uploads live. The tracker below only refreshes
        // via FrameUpdateNotifier, and something in the notifier lifecycle (stale pipeline
        // generation? listener ordering? missed first update?) leaves it at init zeros —
        // every world-space consumer (shadow coords, VL, water fog, cloud shadows) is off
        // by |cameraPos|. Bypass with live reads (no notifier dependence): bilateral kill —
        // cameraPosition live in GL => tracker lifecycle was the fault (then fix it
        // properly); still zero => upload path fault (different fix).
        // NOTE: this drops the >30000 floating-origin shift (tracker-only feature);
        // irrelevant at normal coords, restore shift support with the lifecycle fix.
        // previousCameraPosition uses the live value too (loses the 1-frame lag; same note).
        uniforms
                .uniform1f(ONCE, "near", () -> 0.05)
                .uniform1f(PER_FRAME, "far", CameraUniforms::getRenderDistanceInBlocks)
                .uniform3d(PER_FRAME, "cameraPosition", CameraUniforms::getUnshiftedCameraPosition)
                .uniform1f(PER_FRAME, "eyeAltitude", () -> (float) CameraUniforms.getUnshiftedCameraPosition().y)
                .uniform3d(PER_FRAME, "previousCameraPosition", CameraUniforms::getUnshiftedCameraPosition);
    }

    private static int getRenderDistanceInBlocks() {
        return client.gameSettings.renderDistanceChunks * 16;
    }

    public static Vector3d getUnshiftedCameraPosition() {
        Entity viewEntity = client.getRenderViewEntity();
        if (viewEntity == null) return new Vector3d();
        return JomlConversions.fromVec3(new Vec3d(viewEntity.posX, viewEntity.posY + viewEntity.getEyeHeight(), viewEntity.posZ));
    }

    static class CameraPositionTracker {
        private static final double WALK_RANGE = 30000;
        private static final double TP_RANGE = 1000;
        private final Vector3d shift = new Vector3d();
        private Vector3d previousCameraPosition = new Vector3d();
        private Vector3d currentCameraPosition = new Vector3d();

        CameraPositionTracker(FrameUpdateNotifier notifier) {
            notifier.addListener(this::update);
        }

        private static double getShift(double value, double prevValue) {
            if (Math.abs(value) > WALK_RANGE || Math.abs(value - prevValue) > TP_RANGE) {
                return -(value - (value % WALK_RANGE));
            } else {
                return 0.0;
            }
        }

        private void update() {
            previousCameraPosition = currentCameraPosition;
            currentCameraPosition = getUnshiftedCameraPosition().add(shift);

            updateShift();
        }

        private void updateShift() {
            double dX = getShift(currentCameraPosition.x, previousCameraPosition.x);
            double dZ = getShift(currentCameraPosition.z, previousCameraPosition.z);

            if (dX != 0.0 || dZ != 0.0) {
                applyShift(dX, dZ);
            }
        }

        private void applyShift(double dX, double dZ) {
            shift.x += dX;
            currentCameraPosition.x += dX;
            previousCameraPosition.x += dX;

            shift.z += dZ;
            currentCameraPosition.z += dZ;
            previousCameraPosition.z += dZ;
        }

        public Vector3d getCurrentCameraPosition() {
            return currentCameraPosition;
        }

        public Vector3d getPreviousCameraPosition() {
            return previousCameraPosition;
        }

        public double getCurrentCameraPositionY() {
            return currentCameraPosition.y;
        }
    }
}
