package net.coderbot.iris.compat.sodium.impl.shader_overrides;

import me.jellysquid.mods.sodium.client.gl.device.RenderDevice;
import me.jellysquid.mods.sodium.client.render.chunk.shader.ChunkProgram;
import me.jellysquid.mods.sodium.client.render.chunk.shader.ChunkShaderFogComponent;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gl.program.ProgramImages;
import net.coderbot.iris.gl.program.ProgramSamplers;
import net.coderbot.iris.Iris;
import net.coderbot.iris.gl.program.ProgramUniforms;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.coderbot.iris.uniforms.custom.CustomUniforms;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;


public class IrisChunkProgram extends ChunkProgram {
    // Uniform variable binding indexes
    private final int uModelViewMatrix;
    private final int uNormalMatrix;
    // TEMPORARY probe counter for [UNIFORM RB] (2026-10-08). Remove with it.
    private static int irisUniformProbeCount = 0;

    @Nullable
    private final ProgramUniforms irisProgramUniforms;

    @Nullable
    private final ProgramSamplers irisProgramSamplers;

    @Nullable
    private final ProgramImages irisProgramImages;

    /**
     * Expression-engine uniforms for this terrain program. May be {@code null} in the shadow
     * program case when the pipeline had no pack-level custom uniforms; push is a no-op then.
     */
    @Nullable
    private final CustomUniforms customUniforms;

    public IrisChunkProgram(RenderDevice owner, ResourceLocation name, int handle,
                            @Nullable ProgramUniforms irisProgramUniforms, @Nullable ProgramSamplers irisProgramSamplers,
                            @Nullable ProgramImages irisProgramImages, @Nullable CustomUniforms customUniforms) {
        super(owner, name, handle, ChunkShaderFogComponent.None::new);
        this.uModelViewMatrix = this.getUniformLocation("iris_ModelViewMatrix");
        this.uNormalMatrix = this.getUniformLocation("iris_NormalMatrix");
        this.irisProgramUniforms = irisProgramUniforms;
        this.irisProgramSamplers = irisProgramSamplers;
        this.irisProgramImages = irisProgramImages;
        this.customUniforms = customUniforms;
    }

    public void setup(float modelScale, float textureScale) {
        super.setup(modelScale, textureScale);

        if (irisProgramUniforms != null) {
            irisProgramUniforms.update();
        }

        if (irisProgramSamplers != null) {
            irisProgramSamplers.update();
        }

        if (irisProgramImages != null) {
            irisProgramImages.update();
        }

        // Prefer the gbuffer model-view captured before terrain rendering. Reading the
        // live GL matrix stack here is timing-fragile under the Sodium backend and can
        // feed iris_ModelViewMatrix/iris_NormalMatrix a stale or degenerate matrix.
        // Fall back to the GL stack only if no captured matrix exists yet.
        //
        // 2026-10-09 (ROOT CAUSE FIX): [UNIFORM RB] proved the driver-side value
        // of iris_NormalMatrix stays ZERO despite a sane upload value — i.e. our
        // program is not bound when uniformMatrix runs (the iris updates above
        // leave another/no program bound), so both matrix uploads go nowhere
        // (and feed the 1282 flood). Re-bind explicitly: harmless if already
        // bound, required if not.
        this.bind();

        // Custom uniforms upload into the currently-bound program, so they must be pushed after
        // the explicit bind() above for the same reason the matrix uploads below are.
        if (customUniforms != null) {
            customUniforms.push(this);
        }

        net.coderbot.iris.vendored.joml.Matrix4f modelViewMatrix;
        if (CapturedRenderingState.INSTANCE.getGbufferModelView() != null) {
            modelViewMatrix = new net.coderbot.iris.vendored.joml.Matrix4f(
                    CapturedRenderingState.INSTANCE.getGbufferModelView().getDelegate());
        } else {
            java.nio.FloatBuffer fb = BufferUtils.createFloatBuffer(16);
            org.lwjgl.opengl.GL11.glGetFloat(org.lwjgl.opengl.GL11.GL_MODELVIEW_MATRIX, fb);
            modelViewMatrix = new net.coderbot.iris.vendored.joml.Matrix4f().set(fb);
        }
        net.coderbot.iris.vendored.joml.Matrix4f normalMatrix = new net.coderbot.iris.vendored.joml.Matrix4f(modelViewMatrix);
        normalMatrix.invert();
        normalMatrix.transpose();

        uniformMatrix(uModelViewMatrix, modelViewMatrix);
        uniformMatrix(uNormalMatrix, normalMatrix);

        // TEMPORARY probe (2026-10-08, remove with the terrain-normal verdict):
        // Everything upstream of the shader reads sane (writer/VAO/matrix), yet
        // raw normals are black. Reads the uniform VALUE back from the driver.
        // KILLER: det~=1 => upload works, matrix truly exonerated, remaining
        // suspect is the VAO array-5 pointer state; det~=0/identity or loc=-1
        // => the upload never lands (wrong location or unbound program).
        if (irisUniformProbeCount < 3) {
            irisUniformProbeCount++;
            try {
                java.nio.FloatBuffer rb = BufferUtils.createFloatBuffer(16);
                org.lwjgl.opengl.GL20.glGetUniform(this.handle(), uNormalMatrix, rb);
                net.coderbot.iris.vendored.joml.Matrix4f readback =
                        new net.coderbot.iris.vendored.joml.Matrix4f().set(rb);
                // KILLER-2: which program is actually bound right now? If bound
                // != handle(), every uniformMatrix call in setup() went nowhere
                // (hence the 1282 flood) and both matrices stayed zero — while
                // geometry survives via Relictium's own MVP uniforms.
                int boundNow = org.lwjgl.opengl.GL11.glGetInteger(
                        org.lwjgl.opengl.GL20.GL_CURRENT_PROGRAM);
                Iris.logger.info("[UNIFORM RB] n={} loc={} det={} m00={} m11={} m22={} handle={} bound={}",
                        irisUniformProbeCount, uNormalMatrix, readback.determinant(),
                        readback.m00(), readback.m11(), readback.m22(),
                        this.handle(), boundNow);
            } catch (Exception e) {
                Iris.logger.info("[UNIFORM RB] n={} failed: {}", irisUniformProbeCount, e.toString());
            }
        }
    }

    @Override
    public int getUniformLocation(String name) {
        // NB: We pass through calls involving u_ModelViewProjectionMatrix, u_ModelScale, and u_TextureScale, since
        //     currently patched Iris shader programs use those.

        if ("iris_BlockTex".equals(name) || "iris_LightTex".equals(name)) {
            // Not relevant for Iris shader programs
            return -1;
        }

        try {
            return super.getUniformLocation(name);
        } catch (NullPointerException e) {
            // Suppress getUniformLocation
            return -1;
        }
    }

    private void uniformMatrix(int location, net.coderbot.iris.vendored.joml.Matrix4f matrix) {
        if (location == -1) {
            return;
        }

        FloatBuffer buffer = BufferUtils.createFloatBuffer(16);
        matrix.get(buffer);
        // NB (2026-10-09, black-terrain root cause): JOML get() performs
        // ABSOLUTE puts and never advances the position, so flip() would set
        // limit=0 and upload ZERO floats — leaving the driver-side uniform at
        // its default zeros forever. rewind() keeps limit=16. This exact bug
        // zeroed iris_ModelViewMatrix/iris_NormalMatrix on every terrain draw
        // (UNIFORM RB proved det=0.0 in-driver). The pack-side matrix path
        // (MatrixUniform/JomlMatrixUniform) already uses rewind() correctly.
        buffer.rewind();

        IrisRenderSystem.uniformMatrix4fv(location, false, buffer);
    }
}
