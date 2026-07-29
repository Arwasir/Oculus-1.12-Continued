package net.coderbot.iris.mixin;

import org.spongepowered.asm.mixin.Mixin;

@Mixin(targets = "net.minecraft.client.renderer.GameRenderer", remap = false)
public class MixinGameRenderer_NightVisionCompat {
}
