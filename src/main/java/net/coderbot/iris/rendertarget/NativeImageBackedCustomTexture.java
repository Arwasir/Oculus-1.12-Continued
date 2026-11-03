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

    // LINEAR for pack-supplied textures. This is OptiFine 1.12.2 behaviour and is confirmed by
    // in-client A/B (2026-10-24): switching these to NEAREST+REPEAT made Complementary Unbound's
    // frame-wide dither (`noisetex` in composite.glsl:106 / composite5.glsl:131,
    // `texture2D(noisetex, texCoord * view / 128.0).b`) render as hard per-pixel grain — reported
    // visually as "detailed noise over pixelated" clouds. Reverted.
    //
    // DEAD 2026-10-24: "modern Iris defaults custom textures to NEAREST_REPEAT, therefore the port
    // should too". That is true of modern Iris's generic CustomTextureData path, but it does not
    // transfer to 1.12.2: here the noise texture is the full-screen dither source, and the pack
    // (`texture.noise=lib/textures/noise.png`, no blur./clamp. directive) needs it interpolated.
    // The earlier comment claiming "OptiFine-parity LINEAR" was right about the result even though
    // it cited the wrong reason; the reason is now recorded.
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
