package net.coderbot.iris.uniforms.builtin;

import net.coderbot.iris.Iris;
import net.coderbot.iris.gl.uniform.UniformHolder;
import net.coderbot.iris.gl.uniform.UniformUpdateFrequency;
import net.coderbot.iris.vendored.joml.Matrix4f;

public class BuiltinReplacementUniforms {
    private static final Matrix4f lightmapTextureMatrix;

    static {
        lightmapTextureMatrix = new Matrix4f();
        lightmapTextureMatrix.identity();
        lightmapTextureMatrix.scale(0.00390625f);
        Matrix4f translate = new Matrix4f();
        translate.setTranslation(8.0f, 8.0f, 8.0f);
        lightmapTextureMatrix.mul(translate);
    }

    public static void addBuiltinReplacementUniforms(UniformHolder uniforms) {
        uniforms.uniformMatrix(UniformUpdateFrequency.ONCE, "iris_LightmapTextureMatrix", () -> {
            Iris.logger.warn("A shader appears to require the lightmap texture matrix even after transformations have occurred");
            Iris.logger.warn("Iris handles this correctly but it indicates that the shader is doing weird things with lightmap coordinates");

            return lightmapTextureMatrix;
        });
    }
}
