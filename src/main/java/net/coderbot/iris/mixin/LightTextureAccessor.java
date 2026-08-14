package net.coderbot.iris.mixin;

import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EntityRenderer.class)
public interface LightTextureAccessor {
    @Accessor("lightmapColors")
    int[] getLightTexture();

    @Accessor("lightmapTexture")
    DynamicTexture getLightmapTexture();
}
