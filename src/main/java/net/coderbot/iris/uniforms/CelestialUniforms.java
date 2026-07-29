package net.coderbot.iris.uniforms;

import net.coderbot.iris.JomlConversions;
import net.coderbot.iris.gl.uniform.UniformHolder;
import net.coderbot.iris.vendored.joml.Matrix4f;
import net.coderbot.iris.vendored.joml.Vector4f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;

import java.util.Objects;

import static net.coderbot.iris.gl.uniform.UniformUpdateFrequency.PER_FRAME;

/**
 * @see <a href="https://github.com/IrisShaders/ShaderDoc/blob/master/uniforms.md#celestial-bodies">Uniforms: Celestial bodies</a>
 */
public final class CelestialUniforms {
    private final float sunPathRotation;

    public CelestialUniforms(float sunPathRotation) {
        this.sunPathRotation = sunPathRotation;
    }

    public static float getSunAngle() {
        float skyAngle = getSkyAngle();

        if (skyAngle < 0.75F) {
            return skyAngle + 0.25F;
        } else {
            return skyAngle - 0.75F;
        }
    }

    private static float getShadowAngle() {
        float shadowAngle = getSunAngle();

        if (!isDay()) {
            shadowAngle -= 0.5F;
        }

        return shadowAngle;
    }

    private static Vector4f getUpPosition() {
        Vector4f upVector = new Vector4f(0.0F, 100.0F, 0.0F, 0.0F);

        Matrix4f preCelestial = CapturedRenderingState.INSTANCE.getGbufferModelView().copy().getDelegate();

        preCelestial.rotate((float) Math.toRadians(-90.0F), 0, 1, 0);

        preCelestial.transform(upVector);

        return upVector;
    }

    public static boolean isDay() {
        return getSunAngle() <= 0.5;
    }

    private static WorldClient getWorld() {
        return Objects.requireNonNull(Minecraft.getMinecraft().world);
    }

    private static float getSkyAngle() {
        return getWorld().getCelestialAngle(CapturedRenderingState.INSTANCE.getTickDelta());
    }

    public void addCelestialUniforms(UniformHolder uniforms) {
        uniforms
                .uniform1f(PER_FRAME, "sunAngle", CelestialUniforms::getSunAngle)
                .uniformTruncated3f(PER_FRAME, "sunPosition", this::getSunPosition)
                .uniformTruncated3f(PER_FRAME, "moonPosition", this::getMoonPosition)
                .uniform1f(PER_FRAME, "shadowAngle", CelestialUniforms::getShadowAngle)
                .uniformTruncated3f(PER_FRAME, "shadowLightPosition", this::getShadowLightPosition)
                .uniformTruncated3f(PER_FRAME, "upPosition", CelestialUniforms::getUpPosition);
    }

    private Vector4f getSunPosition() {
        return getCelestialPosition(100.0F);
    }

    private Vector4f getMoonPosition() {
        return getCelestialPosition(-100.0F);
    }

    public Vector4f getShadowLightPosition() {
        return isDay() ? getSunPosition() : getMoonPosition();
    }

    public Vector4f getShadowLightPositionInWorldSpace() {
        return isDay() ? getCelestialPositionInWorldSpace(100.0F) : getCelestialPositionInWorldSpace(-100.0F);
    }

    private Vector4f getCelestialPositionInWorldSpace(float y) {
        Vector4f position = new Vector4f(0.0F, y, 0.0F, 0.0F);

        Matrix4f celestial = new Matrix4f();
        celestial.identity();

        celestial.rotate((float) Math.toRadians(-90.0F), 0, 1, 0);
        celestial.rotate((float) Math.toRadians(sunPathRotation), 0, 0, 1);
        celestial.rotate((float) Math.toRadians(getSkyAngle() * 360.0F), 1, 0, 0);

        celestial.transform(position);

        return position;
    }

    private Vector4f getCelestialPosition(float y) {
        Vector4f position = new Vector4f(0.0F, y, 0.0F, 0.0F);

        Matrix4f celestial = CapturedRenderingState.INSTANCE.getGbufferModelView().copy().getDelegate();

        celestial.rotate((float) Math.toRadians(-90.0F), 0, 1, 0);
        celestial.rotate((float) Math.toRadians(sunPathRotation), 0, 0, 1);
        celestial.rotate((float) Math.toRadians(getSkyAngle() * 360.0F), 1, 0, 0);

        celestial.transform(position);

        return position;
    }
}
