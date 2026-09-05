package net.coderbot.iris.compat.sodium.impl.shader_overrides;

import me.jellysquid.mods.sodium.client.gl.device.RenderDevice;
import me.jellysquid.mods.sodium.client.render.chunk.shader.ChunkProgram;
import me.jellysquid.mods.sodium.client.render.chunk.shader.ChunkShaderFogComponent;
import net.coderbot.iris.Iris;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gl.program.ProgramImages;
import net.coderbot.iris.gl.program.ProgramSamplers;
import net.coderbot.iris.gl.program.ProgramUniforms;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;


public class IrisChunkProgram extends ChunkProgram {
    // Uniform variable binding indexes
    private final int uModelViewMatrix;
    private final int uNormalMatrix;
    // Location of the shader's gbufferModelViewInverse sampler-matrix: uploaded directly
    // from the same local matrix as uModelViewMatrix so the V^-1*V pair in the shader is
    // consistent by construction (-1 when the shader doesn't declare it, e.g. shadow).
    private final int uModelViewInverse;
    // TEMPORARY [SOLIDSTATE] probe throttle. Listed in docs/agent-handoff.md cleanup.
    private static int solidStateCounter = 0;
    // Reused live-matrix buffer (client render thread only). See EXPERIMENT below.
    private static final FloatBuffer LIVE_MODELVIEW_BUFFER = BufferUtils.createFloatBuffer(16);
    // Change-detection: log every distinct per-program state (guarantees each program
    // appears at least once since the name prefixes the key), then stay silent.
    private static String lastSolidStateKey = "";
    private final ResourceLocation programName;

    @Nullable
    private final ProgramUniforms irisProgramUniforms;

    @Nullable
    private final ProgramSamplers irisProgramSamplers;

    @Nullable
    private final ProgramImages irisProgramImages;

    public IrisChunkProgram(RenderDevice owner, ResourceLocation name, int handle,
                            @Nullable ProgramUniforms irisProgramUniforms, @Nullable ProgramSamplers irisProgramSamplers,
                            @Nullable ProgramImages irisProgramImages) {
        super(owner, name, handle, ChunkShaderFogComponent.None::new);
        this.programName = name;
        this.uModelViewMatrix = this.getUniformLocation("iris_ModelViewMatrix");
        this.uNormalMatrix = this.getUniformLocation("iris_NormalMatrix");
        this.uModelViewInverse = this.getUniformLocation("gbufferModelViewInverse");
        // One-shot uniform-location probe (no throttle needed: runs once per program
        // creation). Kills the "iris_ModelViewMatrix never uploaded (location -1, shader
        // reads default zero matrix -> everything clipped -> invisible solid terrain)"
        // theory either way. -1 on SOLID + valid on TRANSLUCENT would explain the
        // pack-independent solid/translucent split exactly.
        Iris.logger.info("[CHUNKLOC] prog={} mvLoc={} nLoc={}", name, this.uModelViewMatrix, this.uNormalMatrix);
        this.irisProgramUniforms = irisProgramUniforms;
        this.irisProgramSamplers = irisProgramSamplers;
        this.irisProgramImages = irisProgramImages;
    }

    public void setup(float modelScale, float textureScale) {
        super.setup(modelScale, textureScale);

        // TEMPORARY [SOLIDSTATE] probe: captures the GL state seen by each sodium-override
        // program at bind time. Kills the depth/cull/scissor/alpha fork either way: SOLID
        // draws execute but rasterize nothing while TRANSLUCENT works with (allegedly) the
        // same matrices — any state difference here IS the root; identical state points at
        // discard/attribute/VBO suspects instead. Heavily throttled: glGet* calls are sync
        // points (perf lesson 2026-09-02), so reads run ~every 3s; change-detection logging
        // guarantees every program is still captured at least once.
        if ((solidStateCounter++ % 180) == 0) {
            boolean depthTest = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_DEPTH_TEST);
            int depthFunc = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_DEPTH_FUNC);
            boolean depthMask = org.lwjgl.opengl.GL11.glGetBoolean(org.lwjgl.opengl.GL11.GL_DEPTH_WRITEMASK);
            boolean cull = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_CULL_FACE);
            int frontFace = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_FRONT_FACE);
            boolean scissor = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
            boolean blend = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_BLEND);
            boolean alphaTest = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_ALPHA_TEST);
            int alphaFunc = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_ALPHA_TEST_FUNC);
            // Scalar getter: LWJGL2 glGetFloat(pname, buffer) demands 16 remaining
            // floats (matrix-sized reads); a 1-float buffer throws IllegalArgumentException
            // here, aborting setup() before uniforms upload (killed solid terrain 0128).
            float alphaRef = org.lwjgl.opengl.GL11.glGetFloat(org.lwjgl.opengl.GL11.GL_ALPHA_TEST_REF);
            String key = programName + "|" + depthTest + depthFunc + depthMask + cull + frontFace
                    + scissor + blend + alphaTest + alphaFunc + alphaRef;
            if (!key.equals(lastSolidStateKey)) {
                lastSolidStateKey = key;
                net.coderbot.iris.Probe.log("SOLIDSTATE", "prog=" + programName + " depthTest=" + depthTest
                        + " depthFunc=" + depthFunc + " depthMask=" + depthMask + " cull=" + cull
                        + " frontFace=" + frontFace + " scissor=" + scissor + " blend=" + blend
                        + " alphaTest=" + alphaTest + " alphaFunc=" + alphaFunc + " alphaRef=" + alphaRef);
            }
        }

        if (irisProgramUniforms != null) {
            irisProgramUniforms.update();
        }

        if (irisProgramSamplers != null) {
            irisProgramSamplers.update();
        }

        if (irisProgramImages != null) {
            irisProgramImages.update();
        }

        // The terrain vertex shader positions vertices as
        //   gl_ProjectionMatrix * gbufferModelView * (gbufferModelViewInverse * iris_ModelViewMatrix * (pos + modelOffset))
        // Reference frames (verified 2026-09-05 against Relictium source + patched GLSL):
        // - iris_Pos is RENDER-origin-relative, iris_ModelOffset is renderOrigin-minus-camera,
        //   so (pos + modelOffset) == worldPos - cameraPos (player space), exactly.
        // - The 1.12.2 GL modelview stack carries NO camera translation (vanilla translates
        //   per-object; verified 2026-09-05: [MVVALS] |mvT|~=1.6 bob-scale while |cam|~=220,
        //   on live reads too). A rotation-only matrix here shifts every vertex by -R*C
        //   at line 454 (gl_Position = proj * gbufferModelView * position), i.e. hundreds
        //   of blocks off-screen: draws execute, zero depth/coverage. That was transparent
        //   terrain on every pack with every matrix variant tried before.
        // FIX (surgical, sodium path only): synthesize the true camera view matrix as
        //   V = R_live with translation column replaced by -R*C (C = unshifted eye pos).
        // Then V*C == 0 and the shader chain reduces to worldPos exactly. The matching
        // gbufferModelViewInverse is uploaded directly below from the same local matrix
        // (never rely on the uniforms-system copy being in sync at draw time).
        net.coderbot.iris.vendored.joml.Matrix4f modelViewMatrix;
        {
            boolean liveReadOk = false;
            net.coderbot.iris.vendored.joml.Matrix4f live = null;
            try {
                LIVE_MODELVIEW_BUFFER.clear();
                org.lwjgl.opengl.GL11.glGetFloat(org.lwjgl.opengl.GL11.GL_MODELVIEW_MATRIX, LIVE_MODELVIEW_BUFFER);
                live = new net.coderbot.iris.vendored.joml.Matrix4f().set(LIVE_MODELVIEW_BUFFER);
                liveReadOk = true;
            } catch (Throwable t) {
                // Setup must never throw (lesson 2026-09-05): fall back to the captured
                // camera matrix and say so loudly instead of failing the whole layer.
                net.coderbot.iris.Probe.log("MVREADFAIL", "live GL read failed, captured fallback: " + t);
            }
            if (!liveReadOk || live == null) {
                net.coderbot.iris.compat.sodium.wrapper.math.Matrix4f captured =
                        net.coderbot.iris.uniforms.CapturedRenderingState.INSTANCE.getGbufferModelView();
                if (captured != null) {
                    live = new net.coderbot.iris.vendored.joml.Matrix4f(captured.getDelegate());
                } else {
                    live = new net.coderbot.iris.vendored.joml.Matrix4f();
                }
                liveReadOk = true;
            }
            // R*C with R rows (JOML mXY = column X row Y; row i = m0i,m1i,m2i).
            net.coderbot.iris.vendored.joml.Vector3d eye =
                    net.coderbot.iris.uniforms.CameraUniforms.getUnshiftedCameraPosition();
            float ex = (float) eye.x;
            float ey = (float) eye.y;
            float ez = (float) eye.z;
            float tx = -(live.m00() * ex + live.m10() * ey + live.m20() * ez);
            float ty = -(live.m01() * ex + live.m11() * ey + live.m21() * ez);
            float tz = -(live.m02() * ex + live.m12() * ey + live.m22() * ez);
            live.m30(tx).m31(ty).m32(tz).m33(1.0f);
            modelViewMatrix = live;
        }
        net.coderbot.iris.vendored.joml.Matrix4f normalMatrix =
                new net.coderbot.iris.vendored.joml.Matrix4f(modelViewMatrix);
        normalMatrix.invert();
        normalMatrix.transpose();
        // Upload the matching inverse directly: guarantees the V^-1*V pair in the shader
        // is consistent no matter what the uniforms system holds at draw time.
        net.coderbot.iris.vendored.joml.Matrix4f modelViewInverse =
                new net.coderbot.iris.vendored.joml.Matrix4f(modelViewMatrix);
        modelViewInverse.invert();

        // TEMPORARY [MVVALS] probe: logs the UPLOADED modelview translation vs the
        // actual camera position (pure Java reads — no GL calls, cannot abort setup).
        // Expect mvT≈-R·C (magnitude ≈ |cam|). If |mvT| collapses back to ~1.6 while
        // |cam| is hundreds, the -R*C synthesis above regressed.
        if ((solidStateCounter % 180) == 0) {
            try {
                java.nio.FloatBuffer mvb = java.nio.ByteBuffer.allocateDirect(64)
                        .order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();
                modelViewMatrix.get(mvb);
                net.coderbot.iris.vendored.joml.Vector3d cp =
                        net.coderbot.iris.uniforms.CameraUniforms.getUnshiftedCameraPosition();
                net.coderbot.iris.Probe.log("MVVALS", "prog=" + programName
                        + " mvT=(" + mvb.get(12) + "," + mvb.get(13) + "," + mvb.get(14) + ")"
                        + " cam=(" + cp.x + "," + cp.y + "," + cp.z + ")");
            } catch (Throwable t) {
                // Probes must never throw in hot paths (lesson 2026-09-05).
                net.coderbot.iris.Probe.log("MVVALS", "prog=" + programName + " unreadable:" + t);
            }
        }

        uniformMatrix(uModelViewMatrix, modelViewMatrix);
        uniformMatrix(uNormalMatrix, normalMatrix);
        uniformMatrix(uModelViewInverse, modelViewInverse);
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
        buffer.flip();

        IrisRenderSystem.uniformMatrix4fv(location, false, buffer);
    }
}
