package net.coderbot.batchedentityrendering.mixin;

import net.minecraft.client.renderer.tileentity.TileEntityEndPortalRenderer;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Vanilla end portal rendering in 1.16 and below is layered, so this is needed. It's not needed in 1.17 though.
 * Disabled for 1.12.2 - body references 1.16+ APIs.
 */
@Mixin(TileEntityEndPortalRenderer.class)
public class MixinTheEndPortalRenderer {
}
