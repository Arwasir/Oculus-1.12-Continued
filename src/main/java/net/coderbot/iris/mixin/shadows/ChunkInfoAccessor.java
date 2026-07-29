package net.coderbot.iris.mixin.shadows;

import org.spongepowered.asm.mixin.Mixin;

@Mixin(targets = "net.minecraft.client.renderer.RenderGlobal$ContainerLocalRenderInformation", remap = false)
public interface ChunkInfoAccessor {
}
