package net.coderbot.batchedentityrendering.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * This Mixin groups banner patterns separately, to not batch the wrong patterns.
 * It has been disabled for now, as the behavior seems to not be required. (IMS, September 2, 2022)
 * Disabled for 1.12.2 - target class doesn't exist.
 */
@Mixin(targets = "net.minecraft.client.renderer.tileentity.TileEntityBannerRenderer", remap = false)
public class MixinBannerRenderer_Disabled {
}
