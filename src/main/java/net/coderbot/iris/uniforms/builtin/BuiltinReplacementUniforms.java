package net.coderbot.iris.uniforms.builtin;

import net.coderbot.iris.gl.uniform.UniformHolder;
import net.coderbot.iris.gl.uniform.UniformUpdateFrequency;
import net.coderbot.iris.vendored.joml.Matrix4f;

public class BuiltinReplacementUniforms {
    private static final Matrix4f lightmapTextureMatrix;

    // 1.12.2 port: OptiFine-style matrix, matching the fork. The ACTIVE vertex
    // format is OUR XHFP (terrain_xhfp/): LIGHT is UNSIGNED_SHORT x2 with
    // normalized=false, and the writer stores RAW values (light & 0xFFFF,
    // 0..240) — exactly like the fork's OculusTerrainVertexType. The pack
    // computes lmCoord from raw coords through this matrix: (v+8)/256, then
    // (x-0.03125)*1.06667 -> [0..1]. A2806-09-08 identity experiment was WRONG
    // for this encoding (identity on raw gives BINARY 0|1: harsh max-bright,
    // no falloff) and is reverted here. (Relictium's own HFP bakes UVs instead,
    // but HFP is their fallback, not our path.)
    static {
        lightmapTextureMatrix = new Matrix4f();
        lightmapTextureMatrix.identity();
        lightmapTextureMatrix.scale(0.00390625f);
        Matrix4f translate = new Matrix4f();
        translate.setTranslation(8.0f, 8.0f, 8.0f);
        lightmapTextureMatrix.mul(translate);
    }

    public static void addBuiltinReplacementUniforms(UniformHolder uniforms) {
        // PER_FRAME (not ONCE): the fork uploads this per-activation after binding,
        // robust against any first-setup miss (a missed ONCE upload stays zero matrix
        // forever => lmcoord 0 => dead ambient/torch). Same constant, so re-uploading
        // when healthy is a no-op. (No warn logs: the sodium path EXPECTS this matrix.)
        uniforms.uniformMatrix(UniformUpdateFrequency.PER_FRAME, "iris_LightmapTextureMatrix", () -> {
            return lightmapTextureMatrix;
        });
    }
}
