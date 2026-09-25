package net.coderbot.iris.rendertarget;

import net.coderbot.iris.vendored.NativeImage;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.lwjgl.opengl.GL11;

import java.util.Objects;
import java.util.Random;

public class NativeImageBackedNoiseTexture extends DynamicTexture {
    private static NativeImage pendingImage;

    private NativeImage nativeImage;

    public NativeImageBackedNoiseTexture(int size) {
        super(create(size));
        this.nativeImage = pendingImage;
        applyLinearFiltering();
    }

    private static java.awt.image.BufferedImage create(int size) {
        NativeImage image = new NativeImage(NativeImage.Format.RGBA, size, size, false);
        Random random = new Random(0);

        for (int x = 0; x < size; x++) {
            for (int y = 0; y < size; y++) {
                int color = random.nextInt() | (255 << 24);

                image.setPixelRGBA(x, y, color);
            }
        }

        pendingImage = image;
        return image.getBufferedImage();
    }

    public void upload() {
        NativeImage image = Objects.requireNonNull(nativeImage);

        GlStateManager.bindTexture(getGlTextureId());
        image.upload(0, 0, 0, 0, 0, image.getWidth(), image.getHeight(), true, false, false, false);
        applyLinearFiltering();
    }

    // Pack fbm (aurora, nebula, clouds) expects smooth interpolated noise.
    // Vanilla DynamicTexture leaves NEAREST-style sampling, which renders as
    // blocky squares (verified 2026-09-26 on the aurora). OptiFine-parity LINEAR.
    private void applyLinearFiltering() {
        int id = getGlTextureId();
        IrisRenderSystem.texParameteri(id, GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        IrisRenderSystem.texParameteri(id, GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
    }
}
