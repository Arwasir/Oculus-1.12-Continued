package net.coderbot.iris.gl.image;

import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gl.framebuffer.GlFramebuffer;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;

/**
 * Clears a custom image that was declared with the {@code clear} flag.
 *
 * <p>Modern Iris uses glClearBuffer{float,int,uint} on a temporary framebuffer. On the 1.12.2
 * port's LWJGL2 bindings, glClearTexImage (GL 4.4 / ARB_clear_texture) handles every image target
 * (including 3D voxel volumes) without the framebuffer-attachment type restrictions; it matches the
 * approach Oculus 1.20.1 used in IrisRenderingPipeline. For GPUs without ARB_clear_texture, the
 * temporary framebuffer + glClear fallback is used for 2D images.</p>
 */
public abstract class ImageClearPass {
    protected final GlImage image;
    protected final GlFramebuffer framebuffer;

    protected ImageClearPass(GlImage image) {
        this.image = image;

        if (!IrisRenderSystem.supportsClearTexture() && image.getTarget() == TextureType.TEXTURE_2D) {
            this.framebuffer = new GlFramebuffer();
            this.framebuffer.addColorAttachment(0, image.getId());
        } else {
            this.framebuffer = null;
        }
    }

    public static ImageClearPass create(GlImage image) {
        return new ClearImage(image);
    }

    public abstract void execute();

    public void destroy() {
        if (framebuffer != null) {
            framebuffer.destroy();
        }
    }

    private static final class ClearImage extends ImageClearPass {
        ClearImage(GlImage image) {
            super(image);
        }

        @Override
        public void execute() {
            if (IrisRenderSystem.supportsClearTexture()) {
                IrisRenderSystem.clearTexImage(image.getId(), 0, image.getFormat().getGlFormat(),
                        image.getPixelTypeGlFormat(), null);
            } else if (framebuffer != null) {
                framebuffer.bind();
                GL11.glDisable(GL11.GL_SCISSOR_TEST);
                GlStateManager.colorMask(true, true, true, true);
                GlStateManager.clearColor(0.0f, 0.0f, 0.0f, 0.0f);
                GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT);
            }
        }
    }
}
