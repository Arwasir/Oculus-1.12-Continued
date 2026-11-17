package net.coderbot.iris.uniforms;

import net.coderbot.iris.gl.uniform.UniformHolder;
import net.coderbot.iris.vendored.joml.Vector3d;
import net.coderbot.iris.vendored.joml.Vector3f;
import net.coderbot.iris.vendored.joml.Vector3i;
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
                .uniform3d(PER_FRAME, "previousCameraPosition", tracker::getPreviousCameraPosition)
                // 2026-11-13: ported 1:1 from Oculus 1.20.1 CameraUniforms.addCameraUniforms.
                // These four were missing here, and a missing uniform is silently zero - the pack
                // still compiles because it declares the uniform itself. Mellow v3.5 gates the
                // block-grid snap before its shadow lookup on IS_IRIS (which this port defines) and
                // uses cameraPositionFract there (shaders/global/lighting/shadows.glsl, the
                // PIXELATED_SHADOWS branch). With a zero the snap ran without the fractional part
                // of the camera position, moving every shadow lookup by fract(cameraPosition) - up
                // to one block - and that offset changed continuously as the player moved, while
                // the shadow map itself stayed correct (docs/evidence-log.md, V-02). Int/Fract are
                // taken from the unshifted position on purpose: only cameraPosition carries the
                // 30000-block shift, so the pair stays consistent across a shift.
                .uniform3i(PER_FRAME, "cameraPositionInt", () -> getCameraPositionInt(getUnshiftedCameraPosition()))
                .uniform3f(PER_FRAME, "cameraPositionFract", () -> getCameraPositionFract(getUnshiftedCameraPosition()))
                .uniform3i(PER_FRAME, "previousCameraPositionInt", () -> getCameraPositionInt(tracker.getPreviousCameraPositionUnshifted()))
                .uniform3f(PER_FRAME, "previousCameraPositionFract", () -> getCameraPositionFract(tracker.getPreviousCameraPositionUnshifted()));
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

    /**
     * Fractional part of the unshifted camera position, with GLSL {@code fract} semantics
     * ({@code x - floor(x)}, always in [0, 1)). The pack-side contract is
     * {@code cameraPositionFract == fract(cameraPosition)}; the shift applied to
     * {@code cameraPosition} is an integer multiple of 30000, so the fractional parts agree and
     * both branches a pack may take give the same result.
     */
    public static Vector3f getCameraPositionFract(Vector3d originalPos) {
        return new Vector3f(
                (float) (originalPos.x - Math.floor(originalPos.x)),
                (float) (originalPos.y - Math.floor(originalPos.y)),
                (float) (originalPos.z - Math.floor(originalPos.z))
        );
    }

    /**
     * Integer part of the unshifted camera position, with GLSL {@code floor} semantics.
     */
    public static Vector3i getCameraPositionInt(Vector3d originalPos) {
        return new Vector3i(
                (int) Math.floor(originalPos.x),
                (int) Math.floor(originalPos.y),
                (int) Math.floor(originalPos.z)
        );
    }

    static class CameraPositionTracker {
        private static final double WALK_RANGE = 30000;
        private static final double TP_RANGE = 1000;
        private final Vector3d shift = new Vector3d();
        private Vector3d previousCameraPosition = new Vector3d();
        private Vector3d currentCameraPosition = new Vector3d();
        // The unshifted pair backs cameraPositionInt/Fract and previousCameraPositionInt/Fract.
        // Kept separately because cameraPosition is shifted to stay small for float precision,
        // and floor/fract of the shifted value would change at every shift.
        private Vector3d previousCameraPositionUnshifted = new Vector3d();
        private Vector3d currentCameraPositionUnshifted = new Vector3d();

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
            previousCameraPositionUnshifted = currentCameraPositionUnshifted;
            currentCameraPosition = getUnshiftedCameraPosition().add(shift);
            currentCameraPositionUnshifted = getUnshiftedCameraPosition();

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

        public Vector3d getPreviousCameraPositionUnshifted() {
            return previousCameraPositionUnshifted;
        }

        public double getCurrentCameraPositionY() {
            return currentCameraPosition.y;
        }
    }
}
