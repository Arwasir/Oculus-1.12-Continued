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
    }

    public void upload() {
        NativeImage image = Objects.requireNonNull(nativeImage);

        GlStateManager.bindTexture(getGlTextureId());
        image.upload(0, 0, 0, 0, 0, image.getWidth(), image.getHeight(), false, false, false, false);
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
