package net.coderbot.iris.mixin;

import org.spongepowered.asm.mixin.Mixin;

@Mixin(targets = "net.minecraft.client.renderer.ItemRenderer", remap = false)
public class MixinItemInHandRenderer {
}
