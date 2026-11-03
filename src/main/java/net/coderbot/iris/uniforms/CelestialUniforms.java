package net.coderbot.iris.uniforms;

import net.coderbot.iris.JomlConversions;
import net.coderbot.iris.Iris;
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

    public static float getShadowAngle() {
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

        // TEMPORARY 2026-10-23: one-shot comparison of the port's sunPosition with
        // BSL's own sunVec formula. Remove with the [SUN] instrumentation.
        if (y > 0.0F ? !iris$loggedSunDebug : !iris$loggedMoonDebug) {
            if (y > 0.0F) {
                iris$loggedSunDebug = true;
            } else {
                iris$loggedMoonDebug = true;
            }
            iris$logCelestialDebug(y, position);
        }

        return position;
    }

    // TEMPORARY 2026-10-23: kill criteria are in docs/agent-handoff.md. path != -40
    // points at PackDirectives/Jcpp; dot(sunN, bslN) far from 1 points at the
    // CelestialUniforms formula; matching vectors point at the capture timing or
    // at BSL's own uniform source.
    private static boolean iris$loggedSunDebug;
    private static boolean iris$loggedMoonDebug;

    private void iris$logCelestialDebug(float y, Vector4f position) {
        WorldClient world = Minecraft.getMinecraft().world;

        if (world == null) {
            return;
        }

        long worldTime = world.getWorldTime();
        float timeAngle = (worldTime % 24000L) / 24000.0F;
        float ang = timeAngle - 0.25F;
        ang -= (float) Math.floor(ang);
        ang = (ang + ((float) Math.cos(ang * Math.PI) * -0.5F + 0.5F - ang) / 3.0F)
                * 2.0F * (float) Math.PI;

        float path = (float) Math.toRadians(sunPathRotation);
        float sx = -(float) Math.sin(ang);
        float sy = (float) Math.cos(ang) * (float) Math.cos(path);
        float sz = -(float) Math.cos(ang) * (float) Math.sin(path);

        Vector4f bslPosition = new Vector4f(sx * 2000.0F, sy * 2000.0F, sz * 2000.0F, 1.0F);
        Matrix4f view = CapturedRenderingState.INSTANCE.getGbufferModelView().copy().getDelegate();
        view.transform(bslPosition);

        double sunLength = Math.sqrt(position.x * position.x + position.y * position.y + position.z * position.z);
        double bslLength = Math.sqrt(bslPosition.x * bslPosition.x + bslPosition.y * bslPosition.y
                + bslPosition.z * bslPosition.z);

        if (sunLength < 1.0E-6D || bslLength < 1.0E-6D) {
            return;
        }

        double sunX = position.x / sunLength;
        double sunY = position.y / sunLength;
        double sunZ = position.z / sunLength;
        double bslX = bslPosition.x / bslLength;
        double bslY = bslPosition.y / bslLength;
        double bslZ = bslPosition.z / bslLength;
        double dot = sunX * bslX + sunY * bslY + sunZ * bslZ;

        Iris.logger.info("[SUN] y={} path={} skyAngle={} timeAngle={} worldTime={} sunN=({},{},{}) bslN=({},{},{}) dot={}",
                y, sunPathRotation, getSkyAngle(), timeAngle, worldTime,
                sunX, sunY, sunZ, bslX, bslY, bslZ, dot);
    }
}
