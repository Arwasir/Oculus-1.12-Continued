package net.coderbot.iris.mixin;

import org.spongepowered.asm.mixin.Mixin;

@Mixin(targets = "net.minecraft.client.renderer.GlStateManager", remap = false)
public class MixinFogRenderer {
}
