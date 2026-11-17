package net.coderbot.iris.compat.sodium.impl.shader_overrides;

import me.jellysquid.mods.sodium.client.gl.device.RenderDevice;
import me.jellysquid.mods.sodium.client.render.chunk.shader.ChunkProgram;
import me.jellysquid.mods.sodium.client.render.chunk.shader.ChunkShaderFogComponent;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gl.program.ProgramImages;
import net.coderbot.iris.gl.program.ProgramSamplers;
import net.coderbot.iris.Iris;
import net.coderbot.iris.gl.program.ProgramUniforms;
import net.coderbot.iris.shadows.ShadowRenderingState;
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
    // TEMPORARY probe timer for [SHADOWMVP] (2026-11-13). One global window for all chunk programs.
    private static long iris$lastMvpLog;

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
        float[] passModelView = net.coderbot.iris.pipeline.PassMatrices.getModelView();

        if (passModelView != null) {
            // The pass published its own model-view for the chunk draws it is issuing
            // (PassMatrices; the shadow pass publishes the model-view it built). This is the same
            // contract modern Iris implements by calling
            // IrisChunkShaderInterface#setModelViewMatrix with the pass's pose stack: the chunk
            // program receives the matrix of the pass it is drawing for and never asks which pass
            // that is. Packs that build their shadow position from gl_ModelViewMatrix - Sundial
            // (Shadow.vert:70 + :125), Mellow, Bliss, photon, Noble, Reverie, Shrimple, Solas,
            // superDuperVanilla, Aurora, RenderPearl - are camera-independent only if they get the
            // shadow model-view here; with the camera matrix the map content swings as the camera
            // rotates.
            modelViewMatrix = new net.coderbot.iris.vendored.joml.Matrix4f().set(passModelView);
        } else if (CapturedRenderingState.INSTANCE.getGbufferModelView() != null) {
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

        // TEMPORARY PROBE 2026-11-13 [SHADOWMVP] (remove with the other shadow probes; cleanup
        // entry in docs/agent-handoff.md). Terrain and entities reach the shadow map by different
        // routes: entities through the fixed-function stack loaded by ShadowRenderer.setupGlState
        // (user reports their shadows are correct), terrain through this program's
        // u_ModelViewProjectionMatrix (user reports terrain shadows are rotated by roughly 90
        // degrees and stretched). This reads the uniform value back during the shadow pass and
        // prints it next to the matrix the engine believes it uploaded, so a mismatch is a fact
        // rather than an inference. One global 5 s window.
        if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
            long now = System.currentTimeMillis();

            if (now - iris$lastMvpLog >= 5000L) {
                iris$lastMvpLog = now;

                try {
                    int mvpLocation = this.getUniformLocation("u_ModelViewProjectionMatrix");
                    FloatBuffer mvpReadback = BufferUtils.createFloatBuffer(16);
                    org.lwjgl.opengl.GL20.glGetUniform(this.handle(), mvpLocation, mvpReadback);
                    net.coderbot.iris.vendored.joml.Matrix4f read =
                            new net.coderbot.iris.vendored.joml.Matrix4f().set(mvpReadback);
                    net.coderbot.iris.compat.sodium.wrapper.math.Matrix4f expectedWrapper =
                            ShadowRenderingState.getShadowModelViewProjection();
                    net.coderbot.iris.vendored.joml.Matrix4f expected = expectedWrapper == null ? null
                            : ((net.coderbot.iris.shadows.Matrix4fAccess) (Object) expectedWrapper).convertToJOML();

                    Iris.logger.info("[SHADOWMVP] loc={} read m00={} m11={} m22={} m30={} m31={} m32={}"
                                    + " | expected m00={} m11={} m22={} m30={} m31={} m32={}",
                            mvpLocation,
                            read.m00(), read.m11(), read.m22(), read.m30(), read.m31(), read.m32(),
                            expected == null ? Float.NaN : expected.m00(), expected == null ? Float.NaN : expected.m11(),
                            expected == null ? Float.NaN : expected.m22(), expected == null ? Float.NaN : expected.m30(),
                            expected == null ? Float.NaN : expected.m31(), expected == null ? Float.NaN : expected.m32());

                    // TEMPORARY PROBE 2026-11-14 [SHADOWMAT] (remove with the other shadow probes;
                    // cleanup entry in docs/agent-handoff.md). [SHADOWMVP] proved u_MVP equals the
                    // engine's P * V, and [SHADOWDIR] proved that P * V is oriented from the sun, so
                    // the terrain reaches the map through a correct view-projection. The remaining
                    // structural difference between terrain and the (correct) entity shadows is the
                    // pack's own round trip: the shadow vertex shader computes
                    //     position = shadowModelViewInverse * shadowProjectionInverse * u_MVP * v
                    //     gl_Position = shadowProjection * shadowModelView * position
                    // which is the identity only when the four inverse/forward uniforms are true
                    // inverses of the pair that produced u_MVP. Any mismatch here rotates and stretches
                    // the terrain inside the map while entity shadows - drawn straight through the GL
                    // stack with the same P * V - stay correct, which is exactly the reported symptom.
                    // Kill: |P*V*Vi*Pi*MVP - MVP| <= 1e-4 means the round trip cancels and the terrain
                    // geometry is not the defect. A large value names the culprit directly, and the
                    // |V-Vengine| / |P-Pengine| pair says whether it is a stale or mismatched uniform.
                    double[] shadowProjection = iris$readUniformMatrix(this.handle(), "shadowProjection");
                    double[] shadowModelView = iris$readUniformMatrix(this.handle(), "shadowModelView");
                    double[] shadowProjectionInverse = iris$readUniformMatrix(this.handle(), "shadowProjectionInverse");
                    double[] shadowModelViewInverse = iris$readUniformMatrix(this.handle(), "shadowModelViewInverse");
                    double[] mvp = iris$toDoubleArray(mvpReadback);

                    if (shadowProjection == null || shadowModelView == null
                            || shadowProjectionInverse == null || shadowModelViewInverse == null) {
                        Iris.logger.info("[SHADOWMAT] missing uniform: projection={} modelView={} projectionInverse={} modelViewInverse={}",
                                shadowProjection != null, shadowModelView != null,
                                shadowProjectionInverse != null, shadowModelViewInverse != null);
                    } else {
                        double[] position = iris$multiply(
                                iris$multiply(shadowModelViewInverse, shadowProjectionInverse), mvp);
                        double[] composed = iris$multiply(
                                iris$multiply(shadowProjection, shadowModelView), position);
                        double[] identity = iris$identity();

                        Iris.logger.info("[SHADOWMAT] |V*Vi-I|={} |P*Pi-I|={} |shader(P*V*Vi*Pi*MVP)-MVP|={}"
                                        + " |V-Vengine|={} |P-Pengine|={}",
                                iris$maxAbsDiff(iris$multiply(shadowModelView, shadowModelViewInverse), identity),
                                iris$maxAbsDiff(iris$multiply(shadowProjection, shadowProjectionInverse), identity),
                                iris$maxAbsDiff(composed, mvp),
                                iris$maxAbsDiff(shadowModelView,
                                        iris$engineMatrix(net.coderbot.iris.pipeline.ShadowRenderer.MODELVIEW)),
                                iris$maxAbsDiff(shadowProjection,
                                        iris$engineMatrix(net.coderbot.iris.pipeline.ShadowRenderer.PROJECTION)));
                    }
                } catch (Exception e) {
                    Iris.logger.info("[SHADOWMVP] failed: {}", e.toString());
                }
            }
        }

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

    // TEMPORARY PROBE 2026-11-14 [SHADOWMAT]: column-major 4x4 helpers. Kept here rather than in a
    // utility class because they are probe-only and must disappear with the probe.
    private static double[] iris$toDoubleArray(FloatBuffer buffer) {
        double[] values = new double[16];

        for (int i = 0; i < 16; i++) {
            values[i] = buffer.get(i);
        }

        return values;
    }

    @Nullable
    private static double[] iris$readUniformMatrix(int program, String name) {
        int location = org.lwjgl.opengl.GL20.glGetUniformLocation(program, name);

        if (location == -1) {
            return null;
        }

        java.nio.FloatBuffer buffer = BufferUtils.createFloatBuffer(16);
        org.lwjgl.opengl.GL20.glGetUniform(program, location, buffer);

        return iris$toDoubleArray(buffer);
    }

    /** Column-major matrix product {@code a * b}, same convention as GLSL. */
    private static double[] iris$multiply(double[] a, double[] b) {
        double[] result = new double[16];

        for (int column = 0; column < 4; column++) {
            for (int row = 0; row < 4; row++) {
                double sum = 0.0;

                for (int k = 0; k < 4; k++) {
                    sum += a[k * 4 + row] * b[column * 4 + k];
                }

                result[column * 4 + row] = sum;
            }
        }

        return result;
    }

    private static double[] iris$identity() {
        double[] identity = new double[16];
        identity[0] = 1.0;
        identity[5] = 1.0;
        identity[10] = 1.0;
        identity[15] = 1.0;
        return identity;
    }

    private static double iris$maxAbsDiff(double[] a, double[] b) {
        if (a == null || b == null) {
            return Double.NaN;
        }

        double max = 0.0;

        for (int i = 0; i < 16; i++) {
            max = Math.max(max, Math.abs(a[i] - b[i]));
        }

        return max;
    }

    @Nullable
    private static double[] iris$engineMatrix(net.coderbot.iris.compat.sodium.wrapper.math.Matrix4f matrix) {
        if (matrix == null) {
            return null;
        }

        float[] array = ((net.coderbot.iris.shadows.Matrix4fAccess) (Object) matrix).copyIntoArray();
        double[] values = new double[16];

        for (int i = 0; i < 16; i++) {
            values[i] = array[i];
        }

        return values;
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
