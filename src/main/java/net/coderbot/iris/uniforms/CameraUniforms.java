package net.coderbot.iris.uniforms;

import net.coderbot.iris.gl.uniform.UniformHolder;
import net.coderbot.iris.vendored.joml.Vector3d;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;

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
        CameraPositionTracker tracker = new CameraPositionTracker(notifier);

        uniforms
                .uniform1f(ONCE, "near", () -> 0.05)
                .uniform1f(PER_FRAME, "far", CameraUniforms::getRenderDistanceInBlocks)
                .uniform3d(PER_FRAME, "cameraPosition", tracker::getCurrentCameraPosition)
                .uniform1f(PER_FRAME, "eyeAltitude", tracker::getCurrentCameraPositionY)
                .uniform3d(PER_FRAME, "previousCameraPosition", tracker::getPreviousCameraPosition);
    }

    private static int getRenderDistanceInBlocks() {
        return client.gameSettings.renderDistanceChunks * 16;
    }

    public static Vector3d getUnshiftedCameraPosition() {
        Entity viewEntity = client.getRenderViewEntity();
        if (viewEntity == null) return new Vector3d();

        // The render camera is interpolated between ticks, but the entity position is
        // only updated 20 times per second. Using posX/posY/posZ here made cameraPosition
        // (and previousCameraPosition) step at tick rate while the view moved smoothly,
        // which shader packs turn into water/wave jitter and TAA reprojection ghosting.
        float tickDelta = CapturedRenderingState.INSTANCE.getTickDelta();
        double x = viewEntity.lastTickPosX + (viewEntity.posX - viewEntity.lastTickPosX) * tickDelta;
        double y = viewEntity.lastTickPosY + (viewEntity.posY - viewEntity.lastTickPosY) * tickDelta
                + viewEntity.getEyeHeight();
        double z = viewEntity.lastTickPosZ + (viewEntity.posZ - viewEntity.lastTickPosZ) * tickDelta;

        return new Vector3d(x, y, z);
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
