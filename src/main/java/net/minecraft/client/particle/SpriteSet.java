package net.minecraft.client.particle;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;

public interface SpriteSet {
    TextureAtlasSprite get(int age, float partialTick);
    int getCount();
}
