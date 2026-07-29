package net.coderbot.iris.mixin.sky;

import org.spongepowered.asm.mixin.Mixin;

@Mixin(targets = "net.minecraft.world.World", remap = false)
public class MixinClientLevelData_DisableVoidPlane {
}
