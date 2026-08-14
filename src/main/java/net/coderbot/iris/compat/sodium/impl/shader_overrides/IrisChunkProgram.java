package net.coderbot.iris.compat.sodium.impl.shader_overrides;

import me.jellysquid.mods.sodium.client.gl.device.RenderDevice;
import me.jellysquid.mods.sodium.client.render.chunk.shader.ChunkProgram;
import me.jellysquid.mods.sodium.client.render.chunk.shader.ChunkShaderFogComponent;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gl.program.ProgramImages;
import net.coderbot.iris.gl.program.ProgramSamplers;
import net.coderbot.iris.gl.program.ProgramUniforms;
import net.coderbot.iris.mixin.LightTextureAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.DynamicTexture;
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

        java.nio.FloatBuffer fb = BufferUtils.createFloatBuffer(16);
        org.lwjgl.opengl.GL11.glGetFloat(org.lwjgl.opengl.GL11.GL_MODELVIEW_MATRIX, fb);
        net.coderbot.iris.vendored.joml.Matrix4f modelViewMatrix = new net.coderbot.iris.vendored.joml.Matrix4f().set(fb);
        net.coderbot.iris.vendored.joml.Matrix4f normalMatrix = new net.coderbot.iris.vendored.joml.Matrix4f(modelViewMatrix);
        normalMatrix.invert();
        normalMatrix.transpose();

        uniformMatrix(uModelViewMatrix, modelViewMatrix);
        uniformMatrix(uNormalMatrix, normalMatrix);

        // Mirror the reference SodiumShader.bindTextures(): bind the atlas and lightmap
        // ourselves on every draw instead of relying on vanilla's unit 0/1 state, so the
        // terrain pass samples the correct textures even if a mod rebinds them mid-frame.
        // 1.12.2 GlStateManager tracks texture state per active unit, so these binds are
        // idempotent and vanilla's later unit-0 binds are unaffected.
        // GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        // DynamicTexture lightmap = ((LightTextureAccessor) Minecraft.getMinecraft().entityRenderer).getLightmapTexture();
        // if (lightmap != null) {
        //     GlStateManager.bindTexture(lightmap.getGlTextureId());
        // }
        // GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        // GlStateManager.bindTexture(Minecraft.getMinecraft().getTextureMapBlocks().getGlTextureId());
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
