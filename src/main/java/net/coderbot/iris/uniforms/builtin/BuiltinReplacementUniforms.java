package net.coderbot.iris.uniforms.builtin;

import net.coderbot.iris.Iris;
import net.coderbot.iris.gl.uniform.UniformHolder;
import net.coderbot.iris.gl.uniform.UniformUpdateFrequency;
import net.coderbot.iris.vendored.joml.Matrix4f;

public class BuiltinReplacementUniforms {
    private static final Matrix4f lightmapTextureMatrix;

    // 1.12.2 port fix (black terrain away from sun, 2026-09-08): IDENTITY, not the
    // OptiFine 1/256+8/256 matrix. Relictium bakes FINAL lightmap UVs into the VAO
    // (ModelVertexUtil.encodeLightMapTexCoord: (sl*256+2048)/65535 -> [0.031..0.969];
    // its own shaders sample u_LightTex with them directly, no matrix). The pack's
    // GetLightMapCoordinates applies this replacement matrix itself, so the OptiFine
    // matrix here double-transforms: (0.97+8)/256 ~= 0.035 -> pack maps to lmcoord 0
    // -> no sky ambient, no torch -> terrain lit by direct sun only (black antisun).
    // Only sodium-path vertex shaders declare this UNIFORM (pack programs define
    // their own local consts), so identity affects exactly the baked-attribute path.
    static {
        lightmapTextureMatrix = new Matrix4f();
        lightmapTextureMatrix.identity();
    }

    public static void addBuiltinReplacementUniforms(UniformHolder uniforms) {
        uniforms.uniformMatrix(UniformUpdateFrequency.ONCE, "iris_LightmapTextureMatrix", () -> {
            Iris.logger.warn("A shader appears to require the lightmap texture matrix even after transformations have occurred");
            Iris.logger.warn("Iris handles this correctly but it indicates that the shader is doing weird things with lightmap coordinates");

            return lightmapTextureMatrix;
        });
    }
}
