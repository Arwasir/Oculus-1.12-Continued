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
    // Location of the shader's gbufferModelViewInverse: uploaded directly from the same
    // local matrix (-1 when undeclared, e.g. shadow program — upload guarded).
    private final int uModelViewInverse;
    // TEMPORARY [SOLIDSTATE] probe throttle. Listed in docs/agent-handoff.md cleanup.
    private static int solidStateCounter = 0;
    // Reused live-matrix buffer (client render thread only). No flip(): native GL writes
    // do not advance position, JOML-set reads absolute from position()=0 (lesson 2026-09-05).
    private static final FloatBuffer LIVE_MODELVIEW_BUFFER = BufferUtils.createFloatBuffer(16);
    // Change-detection: log every distinct per-program state (guarantees each program
    // appears at least once since the name prefixes the key), then stay silent.
    private static String lastSolidStateKey = "";
    // First-sighting set: the shared counter rotates almost entirely onto terrain
    // setups (hundreds per frame vs a handful for translucent/shadow), so counter-gated
    // sampling NEVER hit translucent. First sighting per program bypasses the gate.
    private static final java.util.Set<String> loggedProgNames = new java.util.HashSet<>();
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

        // TEMPORARY [SOLIDSTATE] probe (see field comment). First sighting per program
        // bypasses the counter gate (translucent/shadow setups otherwise never sampled).
        boolean firstSighting = loggedProgNames.add(programName.toString());
        if (firstSighting || (solidStateCounter++ % 180) == 0) {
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
            // Bind check: is THIS program actually bound right now (backend binds before
            // setup)? this.handle() vs CURRENT_PROGRAM mismatch = uploads land elsewhere.
            int boundProg = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL20.GL_CURRENT_PROGRAM);
            // Misrouting check (user hypothesis 2026-09-05: buffers fill but never render):
            // which FBO + viewport are live at setup (draws follow with no rebind, so this
            // is the draw target). Expect the gbuffer FBO (318-ish) + full viewport.
            int setupFb = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            java.nio.IntBuffer setupVp = org.lwjgl.BufferUtils.createIntBuffer(16);
            org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_VIEWPORT, setupVp);
            // Lightmap/atlas unit audit (black-terrain hunt, 2026-09-06): which textures are
            // bound on unit 0 (atlas expected) and unit 1 (lightmap expected) at solid setup.
            // Previous active unit restored afterwards (probes must not leak state).
            int prevUnit = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL13.GL_ACTIVE_TEXTURE);
            org.lwjgl.opengl.GL13.glActiveTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
            int boundTex0 = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_TEXTURE_BINDING_2D);
            org.lwjgl.opengl.GL13.glActiveTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0 + 1);
            int boundTex1 = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_TEXTURE_BINDING_2D);
            org.lwjgl.opengl.GL13.glActiveTexture(prevUnit);
            String key = programName + "|" + depthTest + depthFunc + depthMask + cull + frontFace
                    + scissor + blend + alphaTest + alphaFunc + alphaRef + boundProg + this.handle()
                    + setupFb + setupVp.get(2) + setupVp.get(3) + boundTex0 + boundTex1;
            if (!key.equals(lastSolidStateKey)) {
                lastSolidStateKey = key;
                net.coderbot.iris.Probe.log("SOLIDSTATE", "prog=" + programName + " depthTest=" + depthTest
                        + " depthFunc=" + depthFunc + " depthMask=" + depthMask + " cull=" + cull
                        + " frontFace=" + frontFace + " scissor=" + scissor + " blend=" + blend
                        + " alphaTest=" + alphaTest + " alphaFunc=" + alphaFunc + " alphaRef=" + alphaRef
                        + " bound=" + boundProg + " self=" + this.handle()
                        + " fb=" + setupFb + " vp=" + setupVp.get(2) + "x" + setupVp.get(3)
                        + " tex0=" + boundTex0 + " tex1=" + boundTex1);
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
        // - The shared capture is rotation-only BY DESIGN (A/B verdict 2026-09-05: true
        //   capture regressed sky/mobs consumers that were tuned to rotation-only).
        //   This sodium path alone needs a TRUE camera view V (V*C == 0) for line 454,
        //   so synthesize translation -R*C LOCALLY from the live GL rotation + unshifted
        //   eye pos. The matching inverse below is built from the same local matrix, so
        //   the V^-1*V pair is consistent by construction whatever the shared capture holds.
        net.coderbot.iris.vendored.joml.Matrix4f modelViewMatrix;
        {
            net.coderbot.iris.vendored.joml.Matrix4f base;
            try {
                LIVE_MODELVIEW_BUFFER.clear();
                org.lwjgl.opengl.GL11.glGetFloat(org.lwjgl.opengl.GL11.GL_MODELVIEW_MATRIX, LIVE_MODELVIEW_BUFFER);
                base = new net.coderbot.iris.vendored.joml.Matrix4f().set(LIVE_MODELVIEW_BUFFER);
            } catch (Throwable t) {
                // Setup must never throw: fall back to the shared capture (rotation-only;
                // terrain misplaces but the layer survives) and say so loudly.
                net.coderbot.iris.Probe.log("MVREADFAIL", "live GL read failed, shared-capture fallback: " + t);
                net.coderbot.iris.compat.sodium.wrapper.math.Matrix4f captured =
                        net.coderbot.iris.uniforms.CapturedRenderingState.INSTANCE.getGbufferModelView();
                base = captured != null
                        ? new net.coderbot.iris.vendored.joml.Matrix4f(captured.getDelegate())
                        : new net.coderbot.iris.vendored.joml.Matrix4f();
            }
            // R*C with R rows (JOML mXY = column X row Y; row i = m0i,m1i,m2i).
            net.coderbot.iris.vendored.joml.Vector3d eye =
                    net.coderbot.iris.uniforms.CameraUniforms.getUnshiftedCameraPosition();
            float ex = (float) eye.x;
            float ey = (float) eye.y;
            float ez = (float) eye.z;
            float tx = -(base.m00() * ex + base.m10() * ey + base.m20() * ez);
            float ty = -(base.m01() * ex + base.m11() * ey + base.m21() * ez);
            float tz = -(base.m02() * ex + base.m12() * ey + base.m22() * ez);
            base.m30(tx).m31(ty).m32(tz).m33(1.0f);
            modelViewMatrix = base;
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
        // Expect mvT≈-R·C (magnitude ≈ |cam|). Shares the first-sighting bypass so every
        // program reports at least once (counter alone only ever sampled water).
        if (firstSighting || (solidStateCounter % 180) == 0) {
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

        // TEMPORARY [LIGHTMAP] probe: reads back the CONTENT (avg brightness) of the texture
        // bound on unit 1 (lightmap expected) at setup (listed in agent-handoff cleanup).
        // Kills content-vs-sampling either way: avg~=0 (black texture -> updateLightmap broken
        // or stale bind -> torch can never glow) vs avg>0 (content live -> lmCoord values or
        // sampler routing broken instead). 16x16 RGBA = 1KB, throttled; skips entirely when
        // nothing is bound (no new GL errors injected into the pipeline's error stream).
        if (firstSighting || (solidStateCounter % 300) == 0) {
            try {
                int prevActive = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL13.GL_ACTIVE_TEXTURE);
                org.lwjgl.opengl.GL13.glActiveTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0 + 1);
                int lightTex = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_TEXTURE_BINDING_2D);
                org.lwjgl.opengl.GL13.glActiveTexture(prevActive);
                if (lightTex != 0) {
                    java.nio.ByteBuffer px = java.nio.ByteBuffer.allocateDirect(16 * 16 * 4)
                            .order(java.nio.ByteOrder.nativeOrder());
                    org.lwjgl.opengl.GL11.glGetTexImage(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, 0,
                            org.lwjgl.opengl.GL11.GL_RGBA, org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, px);
                    long sum = 0L;
                    for (int i = 0; i < 16 * 16 * 4; i++) {
                        sum += px.get(i) & 0xFF;
                    }
                    double avg = sum / (double) (16 * 16 * 4);
                    net.coderbot.iris.Probe.log("LIGHTMAP", "prog=" + programName + " tex1=" + lightTex + " avg=" + avg);
                } else {
                    net.coderbot.iris.Probe.log("LIGHTMAP", "prog=" + programName + " tex1=UNBOUND");
                }
            } catch (Throwable t) {
                // Probes must never throw in hot paths (lesson 2026-09-05).
                net.coderbot.iris.Probe.log("LIGHTMAP", "prog=" + programName + " unreadable:" + t);
            }
        }

        // TEMPORARY [UNIVALS] probe: records what the backend FEEDS this setup call
        // plus uniform locations in the bound program (listed in agent-handoff cleanup).
        // NOTE LWJGL2 has no glGetUniformfv vector/matrix getters (only scalar
        // glGetUniformf/i), so values are verified structurally instead: nonzero scales
        // + valid locations + proven binding (bound==self) = uploads land by construction.
        // Kills "backend feeds zero scales" either way (XHFP expects ~0.0004885).
        if (firstSighting || (solidStateCounter % 300) == 0) {
            try {
                int boundNow = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL20.GL_CURRENT_PROGRAM);
                int locMV = org.lwjgl.opengl.GL20.glGetUniformLocation(boundNow, "iris_ModelViewMatrix");
                int locInv = org.lwjgl.opengl.GL20.glGetUniformLocation(boundNow, "gbufferModelViewInverse");
                int locScale = org.lwjgl.opengl.GL20.glGetUniformLocation(boundNow, "u_ModelScale");
                int locCam = org.lwjgl.opengl.GL20.glGetUniformLocation(boundNow, "cameraPosition");
                net.coderbot.iris.Probe.log("UNIVALS", "prog=" + programName + " bound=" + boundNow
                        + " mvLoc=" + locMV + " invLoc=" + locInv
                        + " scaleLoc=" + locScale + " camLoc=" + locCam
                        + " modelScale=" + modelScale + " textureScale=" + textureScale);
            } catch (Throwable t) {
                // Probes must never throw in hot paths (lesson 2026-09-05).
                net.coderbot.iris.Probe.log("UNIVALS", "prog=" + programName + " unreadable:" + t);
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
        buffer.flip();

        IrisRenderSystem.uniformMatrix4fv(location, false, buffer);
    }
}
