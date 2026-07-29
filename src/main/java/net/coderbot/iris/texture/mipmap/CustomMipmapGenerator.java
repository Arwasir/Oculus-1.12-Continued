package net.coderbot.iris.texture.mipmap;

import net.coderbot.iris.vendored.NativeImage;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.jetbrains.annotations.Nullable;

public interface CustomMipmapGenerator {
    NativeImage[] generateMipLevels(NativeImage image, int mipLevel);

    interface Provider {
        @Nullable
        CustomMipmapGenerator getMipmapGenerator(Object info, int atlasWidth, int atlasHeight);
    }
}
