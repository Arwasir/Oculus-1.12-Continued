package net.coderbot.iris.mixin.texture;

import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

@Mixin(targets = "net.minecraft.client.renderer.texture.TextureMap", remap = false)
public interface TextureAtlasAccessor {
    @Accessor("mapRegisteredSprites")
    Map<String, TextureAtlasSprite> getTexturesByName();
}
