package net.coderbot.iris.gl.image;

import net.coderbot.iris.gl.texture.InternalTextureFormat;
import net.coderbot.iris.gl.texture.PixelFormat;
import net.coderbot.iris.gl.texture.PixelType;

/**
 * Parsed {@code image.<name>} declaration from shaders.properties.
 *
 * <p>Mirrors modern Iris/Oculus' ImageInformation record (Java 8 class here).</p>
 */
public final class ImageInformation {
    private final String name;
    private final String samplerName;
    private final TextureType target;
    private final PixelFormat format;
    private final InternalTextureFormat internalTextureFormat;
    private final PixelType type;
    private final int width;
    private final int height;
    private final int depth;
    private final boolean clear;
    private final boolean isRelative;
    private final float relativeWidth;
    private final float relativeHeight;

    public ImageInformation(String name, String samplerName, TextureType target, PixelFormat format,
                            InternalTextureFormat internalTextureFormat, PixelType type, int width, int height,
                            int depth, boolean clear, boolean isRelative, float relativeWidth, float relativeHeight) {
        this.name = name;
        this.samplerName = samplerName;
        this.target = target;
        this.format = format;
        this.internalTextureFormat = internalTextureFormat;
        this.type = type;
        this.width = width;
        this.height = height;
        this.depth = depth;
        this.clear = clear;
        this.isRelative = isRelative;
        this.relativeWidth = relativeWidth;
        this.relativeHeight = relativeHeight;
    }

    public String name() {
        return name;
    }

    public String samplerName() {
        return samplerName;
    }

    public TextureType target() {
        return target;
    }

    public PixelFormat format() {
        return format;
    }

    public InternalTextureFormat internalTextureFormat() {
        return internalTextureFormat;
    }

    public PixelType type() {
        return type;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int depth() {
        return depth;
    }

    public boolean clear() {
        return clear;
    }

    public boolean isRelative() {
        return isRelative;
    }

    public float relativeWidth() {
        return relativeWidth;
    }

    public float relativeHeight() {
        return relativeHeight;
    }
}
