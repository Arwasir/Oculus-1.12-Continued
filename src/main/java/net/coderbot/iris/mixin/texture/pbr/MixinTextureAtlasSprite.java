package net.coderbot.iris.mixin.texture.pbr;

import net.coderbot.iris.texture.pbr.PBRSpriteHolder;
import net.coderbot.iris.texture.pbr.TextureAtlasSpriteExtension;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * NOTE: In 1.12.2, {@link TextureAtlasSprite} does NOT extend AbstractTexture, so this mixin must
 * target the sprite class directly — applying the interface to AbstractTexture would not make
 * TextureAtlasSprite castable to {@link TextureAtlasSpriteExtension}.
 * <p>
 * There is no per-sprite GL deletion lifecycle in 1.12.2 (sprites are dropped wholesale when the
 * atlas reloads), so no close hook is injected here.
 */
@Mixin(TextureAtlasSprite.class)
public class MixinTextureAtlasSprite implements TextureAtlasSpriteExtension {
    @Unique
    private PBRSpriteHolder pbrHolder;

    @Override
    public PBRSpriteHolder getPBRHolder() {
        return pbrHolder;
    }

    @Override
    public PBRSpriteHolder getOrCreatePBRHolder() {
        if (pbrHolder == null) {
            pbrHolder = new PBRSpriteHolder();
        }
        return pbrHolder;
    }
}
