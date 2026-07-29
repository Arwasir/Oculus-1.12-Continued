package net.coderbot.iris.mixin.texture;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = TextureAtlasSprite.class, remap = false)
public class MixinTextureAtlasSprite {
}
