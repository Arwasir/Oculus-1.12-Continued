package net.coderbot.batchedentityrendering.mixin;

import net.minecraft.client.renderer.RenderGlobal;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Entity list sorting - not applicable in 1.12.2 as the entity rendering pipeline
 * is completely different (EntityRenderer.renderWorldPass vs 1.16 LevelRenderer.renderLevel).
 */
@Mixin(value = RenderGlobal.class, priority = 999)
public class MixinLevelRenderer_EntityListSorting {
}
