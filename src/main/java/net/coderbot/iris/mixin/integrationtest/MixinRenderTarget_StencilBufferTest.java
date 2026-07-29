package net.coderbot.iris.mixin.integrationtest;

import org.spongepowered.asm.mixin.Mixin;

/**
 * Tests switching the depth texture of the main Minecraft render target to use a stencil buffer.
 * Disabled for 1.12.2 - references 1.16+ APIs.
 */
@Mixin(targets = "net.minecraft.client.shader.Framebuffer", remap = false)
public class MixinRenderTarget_StencilBufferTest {
}
