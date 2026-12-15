package net.coderbot.iris.gl.image;

import net.coderbot.iris.gl.IrisRenderSystem;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.nio.ByteBuffer;
import java.util.Locale;
import java.util.Optional;

/**
 * Texture targets used by custom images. Like modern Iris' gl.texture.TextureType, this owns
 * allocation of the texture storage for the target.
 */
public enum TextureType {
    TEXTURE_1D(GL11.GL_TEXTURE_1D),
    TEXTURE_2D(GL11.GL_TEXTURE_2D),
    TEXTURE_3D(GL12.GL_TEXTURE_3D);

    private final int glType;

    TextureType(int glType) {
        this.glType = glType;
    }

    public static Optional<TextureType> fromString(String name) {
        try {
            return Optional.of(TextureType.valueOf(name.toUpperCase(Locale.US)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public int getGlType() {
        return glType;
    }

    public void apply(int texture, int sizeX, int sizeY, int sizeZ, int internalFormat, int format, int pixelType, ByteBuffer pixels) {
        switch (this) {
            case TEXTURE_1D:
                IrisRenderSystem.texImage1D(texture, getGlType(), 0, internalFormat, sizeX, 0, format, pixelType, pixels);
                break;
            case TEXTURE_2D:
                IrisRenderSystem.texImage2D(texture, getGlType(), 0, internalFormat, sizeX, sizeY, 0, format, pixelType, pixels);
                break;
            case TEXTURE_3D:
                IrisRenderSystem.texImage3D(texture, getGlType(), 0, internalFormat, sizeX, sizeY, sizeZ, 0, format, pixelType, pixels);
                break;
        }
    }
}
