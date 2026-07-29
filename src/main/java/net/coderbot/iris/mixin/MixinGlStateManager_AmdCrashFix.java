package net.coderbot.iris.mixin;

import org.spongepowered.asm.mixin.Mixin;

/**
 * AMD crash fix for glShaderSource - not applicable in 1.12.2
 * as OpenGlHelper.glShaderSource uses ByteBuffer, not CharSequence.
 */
@Mixin(targets = "net.minecraft.client.renderer.GlStateManager", remap = false)
public class MixinGlStateManager_AmdCrashFix {
}
