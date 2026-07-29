package net.coderbot.iris.mixin.compat.epicfight;

import org.spongepowered.asm.mixin.Mixin;

/**
 * EpicFight compatibility - mod not present in 1.12.2.
 */
@Mixin(targets = "net.minecraft.client.renderer.BufferBuilder", remap = false)
public class MixinEpicFightRenderTypes {
}
