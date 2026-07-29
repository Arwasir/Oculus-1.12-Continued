package net.coderbot.iris.mixin.texture;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.data.AnimationMetadataSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(TextureAtlasSprite.class)
public interface TextureAtlasSpriteAccessor {
    @Accessor("animationMetadata")
    AnimationMetadataSection getMetadata();

    @Accessor("originX")
    int getX();

    @Accessor("originY")
    int getY();

    @Accessor("frameCounter")
    int getFrame();

    @Accessor("frameCounter")
    void setFrame(int frame);

    @Accessor("tickCounter")
    int getSubFrame();

    @Accessor("tickCounter")
    void setSubFrame(int subFrame);
}
