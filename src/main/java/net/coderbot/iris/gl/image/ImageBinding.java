package net.coderbot.iris.gl.image;

import net.coderbot.iris.gl.IrisRenderSystem;
import org.lwjgl.opengl.GL15;

import java.util.function.IntSupplier;

public class ImageBinding {
    private final int imageUnit;
    private final int internalFormat;
    private final IntSupplier textureID;

    public ImageBinding(int imageUnit, int internalFormat, IntSupplier textureID) {
        this.textureID = textureID;
        this.imageUnit = imageUnit;
        this.internalFormat = internalFormat;
    }

    public void update() {
        // We can assume that image bindings are supported here as either the EXT extension or 4.2 core, as otherwise ImageLimits
        // would report that zero image units are supported.
        // NB: layered must be FALSE for plain 2D textures. glBindImageTexture generates
        // GL_INVALID_OPERATION (1286) when layered=TRUE and the texture is not an array texture.
        // 1.2.7 passes false; the backport from newer Iris changed this to true, which produced
        // "1286: Invalid framebuffer operation" every frame for packs with compute/image usage
        // (Complementary's shadowcomp.glsl). Shadow color buffers are plain 2D textures.
        IrisRenderSystem.bindImageTexture(imageUnit, textureID.getAsInt(), 0, false, 0, GL15.GL_READ_WRITE, internalFormat);
    }
}
