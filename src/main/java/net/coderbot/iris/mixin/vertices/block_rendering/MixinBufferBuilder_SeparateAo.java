package net.coderbot.iris.mixin.vertices.block_rendering;

import net.minecraft.client.renderer.BufferBuilder;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = BufferBuilder.class, remap = false)
public class MixinBufferBuilder_SeparateAo {
}
