package net.coderbot.iris.compat.sodium.impl.shader_overrides;

import me.jellysquid.mods.sodium.client.gl.device.RenderDevice;
import me.jellysquid.mods.sodium.client.render.chunk.shader.ChunkProgram;
import me.jellysquid.mods.sodium.client.render.chunk.shader.ChunkShaderFogComponent;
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
        // Upstream Iris 1.16.5 bakes the per-chunk WORLD offset into GL_MODELVIEW_MATRIX and leaves
        // iris_ModelOffset = 0. The 1.12.2 port uses Relictium's Sodium backend, which instead feeds
        // iris_ModelOffset as a CAMERA-RELATIVE per-chunk offset (camera.getChunkModelOffset). That makes
        // (pos + modelOffset) == worldPos - cameraPos, so a plain iris_ModelViewMatrix = gbufferModelView
        // yields a double camera-translation and collapses every chunk onto the camera. Compensate by
        // premultiplying the camera translation back in:
        //   iris_ModelViewMatrix = gbufferModelView * T(cameraPos)
        // where cameraPos = -translationColumn(gbufferModelView). The normal matrix is the rotation part
        // (translation does not affect normals), so inverse-transpose of the above stays correct.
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
        // Relictium's iris_ModelOffset is camera-relative; premultiply the camera translation so the
        // shader's (pos + modelOffset) is treated as world-space by gbufferModelView.
        // cameraPos = -translationColumn(modelViewMatrix). The vendored JOML Matrix4f fields are
        // package-private, so extract the translation via a FloatBuffer (column-major: x,y,z at 12,13,14).
        java.nio.FloatBuffer tb = java.nio.ByteBuffer.allocateDirect(64).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();
        modelViewMatrix.get(tb);
        float camX = -tb.get(12);
        float camY = -tb.get(13);
        float camZ = -tb.get(14);
        net.coderbot.iris.vendored.joml.Matrix4f camTranslate = new net.coderbot.iris.vendored.joml.Matrix4f();
        camTranslate.setTranslation(camX, camY, camZ);
        modelViewMatrix.mul(camTranslate);
        // TEMPORARY PROBE [IRISMV]: confirm gbufferModelView is the camera matrix, not per-chunk.
        {
            java.nio.FloatBuffer liveMV = java.nio.ByteBuffer.allocateDirect(64).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();
            org.lwjgl.opengl.GL11.glGetFloat(org.lwjgl.opengl.GL11.GL_MODELVIEW_MATRIX, liveMV);
            net.coderbot.iris.Probe.log("IRISMV",
                "gbufT=(" + tb.get(12) + "," + tb.get(13) + "," + tb.get(14) + ")" +
                " liveT=(" + liveMV.get(12) + "," + liveMV.get(13) + "," + liveMV.get(14) + ")");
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
