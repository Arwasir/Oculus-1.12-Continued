package net.coderbot.iris.mixin.vertices.immediate;

import net.coderbot.iris.vertices.ImmediateState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(targets = "net.minecraft.client.renderer.WorldVertexBufferUploader", remap = false)
public class MixinBufferSource {

    private boolean iris$notRenderingLevel() {
        return !ImmediateState.isRenderingLevel;
    }
}
