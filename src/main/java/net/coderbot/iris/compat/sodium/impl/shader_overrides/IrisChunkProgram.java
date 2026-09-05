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
        // which only reduces to the correct gl_ProjectionMatrix * gbufferModelView * worldPos when
        // iris_ModelViewMatrix * (pos + modelOffset) == gbufferModelView * worldPos.
        //
        // Reference frames (verified 2026-09-05 against Relictium source + patched GLSL):
        // - iris_Pos is RENDER-origin-relative: ChunkGraphicsState takes container.getRenderX()
        //   = getOriginX() - 8, and the packer stores positions relative to that origin.
        // - iris_ModelOffset is renderOrigin-minus-camera: ChunkCameraContext.getChunkModelOffset
        //   computes state.getX() - camera, where state X is the same render origin. The -8
        //   cancels: (pos + modelOffset) == worldPos - cameraPos (player space), exactly.
        // - Therefore iris_ModelViewMatrix must be the PLAIN camera gbufferModelView:
        //   gbufferModelView * (worldPos - cameraPos) == gbufferModelView * worldPos, because
        //   viewMatrix * cameraPos == 0 (the camera is the origin of view space by definition).
        //   There is no double camera-translation to compensate.
        // - The T(cameraPos) premultiplication previously done here (added 2026-08-27 on the
        //   false "double translation" premise) shifted every sodium-path vertex by +cameraPos
        //   (hundreds of blocks) after gbufferModelViewInverse, i.e. terrain rendered far
        //   off-screen: draws executed, zero depth/coverage, black gbuffer. Upstream Iris uses
        //   the plain camera modelview here as well.
        // EXPERIMENT 2026-09-05 (transparent-terrain hunt): read the modelview LIVE from
        // the GL stack at draw time, mirroring the working fork (OculusRelictiumChunkProgram
        // + MatrixState.updateModelViewMatrix), INSTEAD OF CapturedRenderingState.
        // Decides the whole matrix family at once (see evidence-log for kill conditions).
        // BUFFER SEMANTICS (verified 2026-09-05 the hard way — log showed IOB at set()):
        // LWJGL2 native GL writes do NOT advance the buffer position, so NO flip() here:
        // clear() puts position at 0, the native call fills [0..16), and JOML-set reads
        // absolute from position()=0. A flip() would collapse limit to the un-advanced
        // position (0) and set() dies with IndexOutOfBounds at index 0 — which is exactly
        // what bak-20260905-1610 did on every layer of every frame.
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
            if (liveReadOk) {
                modelViewMatrix = live;
            } else {
                net.coderbot.iris.compat.sodium.wrapper.math.Matrix4f captured =
                        net.coderbot.iris.uniforms.CapturedRenderingState.INSTANCE.getGbufferModelView();
                if (captured != null) {
                    modelViewMatrix = new net.coderbot.iris.vendored.joml.Matrix4f(captured.getDelegate());
                } else {
                    java.nio.FloatBuffer fb = BufferUtils.createFloatBuffer(16);
                    org.lwjgl.opengl.GL11.glGetFloat(org.lwjgl.opengl.GL11.GL_MODELVIEW_MATRIX, fb);
                    modelViewMatrix = new net.coderbot.iris.vendored.joml.Matrix4f().set(fb);
                }
            }
        }
        net.coderbot.iris.vendored.joml.Matrix4f normalMatrix =
                new net.coderbot.iris.vendored.joml.Matrix4f(modelViewMatrix);
        normalMatrix.invert();
        normalMatrix.transpose();

        // TEMPORARY [MVVALS] probe: logs the captured modelview translation vs the
        // actual camera position (pure Java reads — no GL calls, cannot abort setup).
        // Kills the stale-capture family either way: |mvT|≈0 (or shadow-scale) while
        // |cam| is hundreds of blocks = capture is NOT the camera (fix capture point);
        // mvT≈-R·C (magnitude ≈ |cam|) = capture correct = matrices DEAD as a family,
        // move to discard/attribute/VBO suspects. Throttled with the state probe.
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
