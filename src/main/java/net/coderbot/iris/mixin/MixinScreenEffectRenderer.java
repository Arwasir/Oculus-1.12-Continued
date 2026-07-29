package net.coderbot.iris.mixin;

import org.spongepowered.asm.mixin.Mixin;

@Mixin(targets = "net.minecraft.client.renderer.RenderGlobal", remap = false)
public class MixinScreenEffectRenderer {
}
