package net.coderbot.iris.mixin.vertices;

import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.coderbot.iris.block_rendering.BlockRenderingSettings;
import net.coderbot.iris.vertices.IrisVertexFormats;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.renderer.vertex.VertexBuffer")
public class MixinVertexBuffer {
    @Shadow
    @Final
    @Mutable
    private VertexFormat vertexFormat;

    @Inject(method = "<init>", at = @At("RETURN"), require = 0)
    private void iris$onInit(VertexFormat format, CallbackInfo ci) {
        if (BlockRenderingSettings.INSTANCE.shouldUseExtendedVertexFormat()) {
            if (format == DefaultVertexFormats.BLOCK) {
                this.vertexFormat = IrisVertexFormats.TERRAIN;
            } else if (format == DefaultVertexFormats.ITEM) {
                this.vertexFormat = IrisVertexFormats.ENTITY;
            }
        }
    }
}
