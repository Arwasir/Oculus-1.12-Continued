package net.coderbot.iris.mixin.vertices;

import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.coderbot.iris.block_rendering.BlockRenderingSettings;
import net.coderbot.iris.vertices.ImmediateState;
import net.coderbot.iris.vertices.IrisVertexFormats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ensures that the correct state for the extended vertex format is set up when needed.
 */
@Mixin(VertexFormat.class)
public class MixinVertexFormat {
    @Inject(method = "setupBufferState", at = @At("HEAD"), cancellable = true, require = 0)
    private void iris$onSetupBufferState(CallbackInfo ci) {
    }

    @Inject(method = "clearBufferState", at = @At("HEAD"), cancellable = true, require = 0)
    private void iris$onClearBufferState(CallbackInfo ci) {
    }
}
