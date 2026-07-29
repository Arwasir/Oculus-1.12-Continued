package net.coderbot.iris.mixin.fantastic;

import org.spongepowered.asm.mixin.Mixin;

/**
 * Uses the PhasedParticleManager changes to render opaque particles much earlier than other particles.
 * Disabled for 1.12.2 - target class (LevelRenderer) doesn't exist.
 */
@Mixin(targets = "net.minecraft.client.renderer.RenderGlobal", remap = false)
public class MixinLevelRenderer {
}
