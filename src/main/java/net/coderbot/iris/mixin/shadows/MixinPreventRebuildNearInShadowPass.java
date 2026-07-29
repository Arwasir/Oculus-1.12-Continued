package net.coderbot.iris.mixin.shadows;

import net.coderbot.iris.pipeline.ShadowRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderGlobal;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Prevent nearby chunks from being rebuilt on the main thread in the shadow pass.
 * In 1.12.2, setupTerrain is on RenderGlobal, not LevelRenderer.
 */
@Mixin(value = RenderGlobal.class, priority = 1010)
public class MixinPreventRebuildNearInShadowPass {
}
