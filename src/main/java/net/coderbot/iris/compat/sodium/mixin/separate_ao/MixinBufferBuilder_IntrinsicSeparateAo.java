package net.coderbot.iris.compat.sodium.mixin.separate_ao;

import net.minecraft.client.renderer.BufferBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = BufferBuilder.class, priority = 1010)
public class MixinBufferBuilder_IntrinsicSeparateAo {
    @Shadow
    private boolean fastFormat;
}
