package net.coderbot.iris.gl.image;

import net.coderbot.iris.gl.GLDebug;
import net.coderbot.iris.gl.GlResource;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gl.texture.InternalTextureFormat;
import net.coderbot.iris.gl.texture.PixelFormat;
import net.coderbot.iris.gl.texture.PixelType;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A custom GL texture declared through {@code image.<name>} in shaders.properties.
 *
 * <p>Adapted from modern Iris/Oculus GlImage for the 1.12.2 port: LWJGL2, no DSA, explicit
 * target binding. The texture ID -> target map lets the port's 2D-only SamplerBinding bind 1D/3D
 * image sampler targets without changing the sampler infrastructure.</p>
 */
public class GlImage extends GlResource {
    private static final Map<Integer, Integer> TEXTURE_TARGETS = new ConcurrentHashMap<>();

    protected final String name;
    protected final String samplerName;
    protected final TextureType target;
    protected final PixelFormat format;
    protected final InternalTextureFormat internalTextureFormat;
    protected final PixelType pixelType;
    private final boolean clear;

    public GlImage(String name, String samplerName, TextureType target, PixelFormat format, InternalTextureFormat internalFormat, PixelType pixelType, boolean clear, int width, int height, int depth) {
        super(IrisRenderSystem.createTexture(target.getGlType()));

        this.name = name;
        this.samplerName = samplerName;
        this.target = target;
        this.format = format;
        this.internalTextureFormat = internalFormat;
        this.pixelType = pixelType;
        this.clear = clear;

        TEXTURE_TARGETS.put(getGlId(), target.getGlType());
        GLDebug.nameObject(GL11.GL_TEXTURE, getGlId(), name);

        IrisRenderSystem.bindTextureForSetup(target.getGlType(), getGlId());
        target.apply(getGlId(), width, height, depth, internalFormat.getGlFormat(), format.getGlFormat(), getPixelTypeGlFormat(), null);

        setup(getGlId(), width, height, depth);

        IrisRenderSystem.bindTextureForSetup(target.getGlType(), 0);
    }

    /**
     * Returns the GL texture target for a texture created by GlImage, or 0 if the texture is not a
     * custom image. Used by IrisRenderSystem.bindTextureToUnit to bind non-2D sampler targets.
     */
    public static int getTargetOfTexture(int texture) {
        if (texture == 0) {
            return 0;
        }

        Integer target = TEXTURE_TARGETS.get(texture);
        return target == null ? 0 : target;
    }

    /**
     * Port PixelType.UNSIGNED_INT is currently mapped to GL_UNSIGNED_BYTE in gl.texture.PixelType;
     * use the correct enum value here without touching that shared enum.
     */
    public int getPixelTypeGlFormat() {
        if (pixelType == PixelType.UNSIGNED_INT) {
            return GL11.GL_UNSIGNED_INT;
        }

        return pixelType.getGlFormat();
    }

    protected void setup(int texture, int width, int height, int depth) {
        boolean isInteger = internalTextureFormat.getPixelFormat().isInteger();
        int glTarget = target.getGlType();

        IrisRenderSystem.bindTextureForSetup(glTarget, texture);

        GL11.glTexParameteri(glTarget, GL11.GL_TEXTURE_MIN_FILTER, isInteger ? GL11.GL_NEAREST : GL11.GL_LINEAR);
        GL11.glTexParameteri(glTarget, GL11.GL_TEXTURE_MAG_FILTER, isInteger ? GL11.GL_NEAREST : GL11.GL_LINEAR);
        GL11.glTexParameteri(glTarget, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);

        if (height > 0) {
            GL11.glTexParameteri(glTarget, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        }

        if (depth > 0) {
            GL11.glTexParameteri(glTarget, GL12.GL_TEXTURE_WRAP_R, GL12.GL_CLAMP_TO_EDGE);
        }

        GL11.glTexParameteri(glTarget, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        GL11.glTexParameteri(glTarget, GL12.GL_TEXTURE_MIN_LOD, 0);
        GL11.glTexParameteri(glTarget, GL12.GL_TEXTURE_MAX_LOD, 0);
        GL11.glTexParameterf(glTarget, GL14.GL_TEXTURE_LOD_BIAS, 0.0F);

        if (IrisRenderSystem.supportsClearTexture()) {
            IrisRenderSystem.clearTexImage(texture, 0, format.getGlFormat(), getPixelTypeGlFormat(), null);
        }
    }

    public String getName() {
        return name;
    }

    public String getSamplerName() {
        return samplerName;
    }

    public TextureType getTarget() {
        return target;
    }

    public boolean shouldClear() {
        return clear;
    }

    public int getId() {
        return getGlId();
    }

    /**
     * This makes the image aware of a new render target. Depending on the image's properties, it may not follow these targets.
     *
     * @param width  The width of the main render target.
     * @param height The height of the main render target.
     */
    public void updateNewSize(int width, int height) {
    }

    @Override
    protected void destroyInternal() {
        int id = getGlId();
        TEXTURE_TARGETS.remove(id);
        GlStateManager.deleteTexture(id);
    }

    public InternalTextureFormat getInternalFormat() {
        return internalTextureFormat;
    }

    @Override
    public String toString() {
        return "GlImage name " + name + " format " + format + "internalformat " + internalTextureFormat + " pixeltype " + pixelType;
    }

    public PixelFormat getFormat() {
        return format;
    }

    public PixelType getPixelType() {
        return pixelType;
    }

    public static class Relative extends GlImage {
        private final float relativeHeight;
        private final float relativeWidth;

        public Relative(String name, String samplerName, PixelFormat format, InternalTextureFormat internalFormat, PixelType pixelType, boolean clear, float relativeWidth, float relativeHeight, int currentWidth, int currentHeight) {
            super(name, samplerName, TextureType.TEXTURE_2D, format, internalFormat, pixelType, clear, (int) (currentWidth * relativeWidth), (int) (currentHeight * relativeHeight), 0);

            this.relativeWidth = relativeWidth;
            this.relativeHeight = relativeHeight;
        }

        @Override
        public void updateNewSize(int width, int height) {
            int newWidth = (int) (width * relativeWidth);
            int newHeight = (int) (height * relativeHeight);

            IrisRenderSystem.bindTextureForSetup(target.getGlType(), getGlId());
            target.apply(getGlId(), newWidth, newHeight, 0, internalTextureFormat.getGlFormat(), format.getGlFormat(), getPixelTypeGlFormat(), null);

            int texture = getGlId();

            setup(texture, newWidth, newHeight, 0);

            IrisRenderSystem.bindTextureForSetup(target.getGlType(), 0);
        }
    }
}
