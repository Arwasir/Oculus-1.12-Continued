package net.coderbot.iris.uniforms;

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
        addShadowArrayMatrix(uniforms, "Projection", () -> ShadowMatrices.createOrthoMatrix(directives.getShadowDirectives().getDistance()));
    }

    private static Supplier<net.coderbot.iris.vendored.joml.Matrix4f> toJoml(Supplier<net.coderbot.iris.compat.sodium.wrapper.math.Matrix4f> sodiumSupplier) {
        return () -> sodiumSupplier.get().getDelegate();
    }

    private static void addMatrix(UniformHolder uniforms, String name, Supplier<net.coderbot.iris.vendored.joml.Matrix4f> supplier) {
        uniforms
                .uniformMatrix(PER_FRAME, "gbuffer" + name, supplier)
                .uniformJomlMatrix(PER_FRAME, "gbuffer" + name + "Inverse", new Inverted(supplier))
                .uniformMatrix(PER_FRAME, "gbufferPrevious" + name, new Previous(supplier));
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
        private final Supplier<net.coderbot.iris.vendored.joml.Matrix4f> parent;
        private net.coderbot.iris.vendored.joml.Matrix4f previous;

        Previous(Supplier<net.coderbot.iris.vendored.joml.Matrix4f> parent) {
            this.parent = parent;
            this.previous = new net.coderbot.iris.vendored.joml.Matrix4f();
        }

        @Override
        public net.coderbot.iris.vendored.joml.Matrix4f get() {
            net.coderbot.iris.vendored.joml.Matrix4f copy = new net.coderbot.iris.vendored.joml.Matrix4f(parent.get());
            net.coderbot.iris.vendored.joml.Matrix4f prev = new net.coderbot.iris.vendored.joml.Matrix4f(this.previous);

            this.previous = copy;

            return prev;
        }
    }
}
