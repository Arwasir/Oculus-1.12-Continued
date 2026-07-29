package net.coderbot.iris.mixin.vertices;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL20;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

/**
 * Fixes a copy-paste error relevant with generic vertex attributes
 */
@Mixin(GlStateManager.class)
public class MixinGlStateManager {
    /**
     * @author coderbot16
     * @reason Fix mojang copy-paste error
     */
    @Overwrite
    public static void _disableVertexAttribArray(int index) {
        // RenderSystem.assertThread(RenderSystem::isOnRenderThread);
        GL20.glDisableVertexAttribArray(index);
    }
}
