package net.coderbot.iris.rendertarget;

import net.coderbot.iris.vendored.NativeImage;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.shaderpack.texture.CustomTextureData;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Objects;

public class NativeImageBackedCustomTexture extends DynamicTexture {
    private static NativeImage pendingImage;

    private NativeImage nativeImage;

    public NativeImageBackedCustomTexture(CustomTextureData.PngData textureData) throws IOException {
        super(create(textureData.getContent()));
        this.nativeImage = pendingImage;
        applyLinearFiltering();
    }

    public void upload() {
        NativeImage image = Objects.requireNonNull(nativeImage);

        GlStateManager.bindTexture(getGlTextureId());
        image.upload(0, 0, 0, 0, 0, image.getWidth(), image.getHeight(), false, false, false, false);
        applyLinearFiltering();
    }

    // Pack fbm/noise textures (noise.png, cloud-water.png) are authored smooth and
    // sampled interpolated. Without explicit filtering they stay NEAREST and every
    // interpolated lookup turns blocky (verified 2026-09-26 on aurora + Unbound
    // clouds). OptiFine-parity LINEAR, same as the generated noise texture.
    private void applyLinearFiltering() {
        int id = getGlTextureId();
        IrisRenderSystem.texParameteri(id, GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        IrisRenderSystem.texParameteri(id, GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
    }

    private static java.awt.image.BufferedImage create(byte[] content) throws IOException {
        ByteBuffer buffer = ByteBuffer.allocateDirect(content.length);
        buffer.put(content);
        buffer.flip();

        NativeImage image = NativeImage.read(buffer);
        pendingImage = image;
        return image.getBufferedImage();
    }
}
