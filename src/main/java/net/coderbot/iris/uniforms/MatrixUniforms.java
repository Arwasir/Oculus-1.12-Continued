package net.coderbot.iris.uniforms;

import net.coderbot.iris.Iris;
import net.coderbot.iris.gl.uniform.UniformHolder;
import net.coderbot.iris.pipeline.ShadowRenderer;
import net.coderbot.iris.shaderpack.PackDirectives;
import net.coderbot.iris.shadow.ShadowMatrices;

import java.nio.FloatBuffer;
import java.util.function.Supplier;

import static net.coderbot.iris.gl.uniform.UniformUpdateFrequency.PER_FRAME;

public final class MatrixUniforms {
    private MatrixUniforms() {
    }

    public static void addMatrixUniforms(UniformHolder uniforms, PackDirectives directives) {
        addMatrix(uniforms, "ModelView", toJoml(CapturedRenderingState.INSTANCE::getGbufferModelView));
        // TODO: In some cases, gbufferProjectionInverse takes on a value much different than OptiFine...
        // We need to audit Mojang's linear algebra.
        addMatrix(uniforms, "Projection", toJoml(CapturedRenderingState.INSTANCE::getGbufferProjection));
        addShadowMatrix(uniforms, "ModelView", () -> {
            net.coderbot.iris.compat.sodium.wrapper.vertex.PoseStack poseStack =
                    ShadowRenderer.createShadowModelView(directives.getSunPathRotation(), directives.getShadowDirectives().getIntervalSize());
            return poseStack.last().pose().getDelegate();
        });
        // The raster projection in ShadowRenderer and this uniform must be built from the same
        // triple, otherwise the map is rasterised with one depth slab and sampled through another.
        // -1.0 is resolved inside the getters, so both call sites see the same values.
        addShadowArrayMatrix(uniforms, "Projection", () -> ShadowMatrices.createOrthoMatrix(
                directives.getShadowDirectives().getDistance(),
                directives.getShadowDirectives().getNearPlane(),
                directives.getShadowDirectives().getFarPlane()));
    }

    private static Supplier<net.coderbot.iris.vendored.joml.Matrix4f> toJoml(Supplier<net.coderbot.iris.compat.sodium.wrapper.math.Matrix4f> sodiumSupplier) {
        return () -> sodiumSupplier.get().getDelegate();
    }

    private static void addMatrix(UniformHolder uniforms, String name, Supplier<net.coderbot.iris.vendored.joml.Matrix4f> supplier) {
        uniforms
                .uniformMatrix(PER_FRAME, "gbuffer" + name, supplier)
                .uniformJomlMatrix(PER_FRAME, "gbuffer" + name + "Inverse", new Inverted(supplier))
                .uniformMatrix(PER_FRAME, "gbufferPrevious" + name, new Previous(supplier, "gbufferPrevious" + name));
    }

    private static void addShadowMatrix(UniformHolder uniforms, String name, Supplier<net.coderbot.iris.vendored.joml.Matrix4f> supplier) {
        uniforms
                .uniformMatrix(PER_FRAME, "shadow" + name, supplier)
                .uniformJomlMatrix(PER_FRAME, "shadow" + name + "Inverse", new Inverted(supplier));
    }

    private static void addShadowArrayMatrix(UniformHolder uniforms, String name, Supplier<float[]> supplier) {
        uniforms
                .uniformMatrixFromArray(PER_FRAME, "shadow" + name, supplier)
                .uniformJomlMatrix(PER_FRAME, "shadow" + name + "Inverse", new InvertedArrayMatrix(supplier));
    }

    private static class Inverted implements Supplier<net.coderbot.iris.vendored.joml.Matrix4f> {
        private final Supplier<net.coderbot.iris.vendored.joml.Matrix4f> parent;

        Inverted(Supplier<net.coderbot.iris.vendored.joml.Matrix4f> parent) {
            this.parent = parent;
        }

        @Override
        public net.coderbot.iris.vendored.joml.Matrix4f get() {
            net.coderbot.iris.vendored.joml.Matrix4f copy = new net.coderbot.iris.vendored.joml.Matrix4f(parent.get());
            copy.invert();
            return copy;
        }
    }

    private static class InvertedArrayMatrix implements Supplier<net.coderbot.iris.vendored.joml.Matrix4f> {
        private final Supplier<float[]> parent;

        InvertedArrayMatrix(Supplier<float[]> parent) {
            this.parent = parent;
        }

        @Override
        public net.coderbot.iris.vendored.joml.Matrix4f get() {
            FloatBuffer buffer = FloatBuffer.allocate(16);
            buffer.put(parent.get());
            buffer.rewind();

            net.coderbot.iris.vendored.joml.Matrix4f matrix4f = new net.coderbot.iris.vendored.joml.Matrix4f(buffer);
            matrix4f.invert();

            return matrix4f;
        }
    }

    private static class Previous implements Supplier<net.coderbot.iris.vendored.joml.Matrix4f> {
        // TEMPORARY PROBE 2026-11-09 (remove with [PREVMAT]): one global 5 s window.
        // Kill condition: during a camera rotation, prev == cur (equal=true) means the
        // previous matrix is not advancing and the TAA/motion-blur reprojection is being
        // fed the current frame's matrix.
        private static long iris$lastPrevMatLog = 0L;

        private final Supplier<net.coderbot.iris.vendored.joml.Matrix4f> parent;
        private final String name;
        private net.coderbot.iris.vendored.joml.Matrix4f previous;

        Previous(Supplier<net.coderbot.iris.vendored.joml.Matrix4f> parent, String name) {
            this.parent = parent;
            this.name = name;
            this.previous = new net.coderbot.iris.vendored.joml.Matrix4f();
        }

        @Override
        public net.coderbot.iris.vendored.joml.Matrix4f get() {
            net.coderbot.iris.vendored.joml.Matrix4f copy = new net.coderbot.iris.vendored.joml.Matrix4f(parent.get());
            net.coderbot.iris.vendored.joml.Matrix4f prev = new net.coderbot.iris.vendored.joml.Matrix4f(this.previous);

            this.previous = copy;

            long now = System.currentTimeMillis();
            if (now - iris$lastPrevMatLog >= 5000L) {
                iris$lastPrevMatLog = now;
                Iris.logger.info("[PREVMAT] " + name
                        + " frame=" + SystemTimeUniforms.COUNTER.getAsInt()
                        + " prevT=(" + prev.m30() + "," + prev.m31() + "," + prev.m32() + ")"
                        + " curT=(" + copy.m30() + "," + copy.m31() + "," + copy.m32() + ")"
                        + " prevR=(" + prev.m00() + "," + prev.m01() + "," + prev.m10() + "," + prev.m11() + ")"
                        + " curR=(" + copy.m00() + "," + copy.m01() + "," + copy.m10() + "," + copy.m11() + ")"
                        + " equal=" + prev.equals(copy));
            }

            return prev;
        }
    }
}
