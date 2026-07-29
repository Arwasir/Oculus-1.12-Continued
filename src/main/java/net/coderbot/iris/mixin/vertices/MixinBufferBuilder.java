package net.coderbot.iris.mixin.vertices;

import net.minecraft.client.renderer.BufferBuilder;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = BufferBuilder.class, remap = false)
public class MixinBufferBuilder {
}
