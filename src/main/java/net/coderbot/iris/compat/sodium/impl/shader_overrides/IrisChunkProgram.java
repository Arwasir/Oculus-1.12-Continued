package net.coderbot.iris.compat.sodium.impl.shader_overrides;

import me.jellysquid.mods.sodium.client.gl.device.RenderDevice;
import me.jellysquid.mods.sodium.client.render.chunk.shader.ChunkProgram;
import me.jellysquid.mods.sodium.client.render.chunk.shader.ChunkShaderFogComponent;
import net.coderbot.iris.Iris;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gl.program.ProgramImages;
import net.coderbot.iris.gl.program.ProgramSamplers;
import net.coderbot.iris.gl.program.ProgramUniforms;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;


public class IrisChunkProgram extends ChunkProgram {
    // Uniform variable binding indexes
    private final int uModelViewMatrix;
    private final int uNormalMatrix;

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
        net.coderbot.iris.compat.sodium.wrapper.math.Matrix4f captured =
                CapturedRenderingState.INSTANCE.getGbufferModelView();
        net.coderbot.iris.vendored.joml.Matrix4f modelViewMatrix;
        if (captured != null) {
            modelViewMatrix = new net.coderbot.iris.vendored.joml.Matrix4f(captured.getDelegate());
        } else {
            java.nio.FloatBuffer fb = BufferUtils.createFloatBuffer(16);
            org.lwjgl.opengl.GL11.glGetFloat(org.lwjgl.opengl.GL11.GL_MODELVIEW_MATRIX, fb);
            modelViewMatrix = new net.coderbot.iris.vendored.joml.Matrix4f().set(fb);
        }
        net.coderbot.iris.vendored.joml.Matrix4f normalMatrix =
                new net.coderbot.iris.vendored.joml.Matrix4f(modelViewMatrix);
        normalMatrix.invert();
        normalMatrix.transpose();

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
