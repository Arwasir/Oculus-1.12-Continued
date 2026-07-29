package net.coderbot.batchedentityrendering.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Adds entity batching debug information to the debug screen. Uses a priority of 1010
 * so that we apply after other mixins to the debug screen (such as the one that adds Iris
 * shader pack information), so that the entity batching debug logic appears at the bottom.
 * Disabled for 1.12.2 - references 1.16+ APIs.
 */
@Mixin(targets = "net.minecraft.client.gui.GuiOverlayDebug", priority = 1010, remap = false)
public abstract class MixinDebugScreenOverlay {
}
