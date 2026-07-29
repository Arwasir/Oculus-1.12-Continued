package net.coderbot.iris.rendertarget;

import net.coderbot.iris.vendored.NativeImage;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;

import java.util.Objects;
import java.util.Random;

public class NativeImageBackedNoiseTexture extends DynamicTexture {
    private static NativeImage pendingImage;

    private NativeImage nativeImage;

    public NativeImageBackedNoiseTexture(int size) {
        super(create(size));
        this.nativeImage = pendingImage;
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
    }
}
