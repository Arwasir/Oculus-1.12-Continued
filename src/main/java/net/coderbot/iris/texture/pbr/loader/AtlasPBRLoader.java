package net.coderbot.iris.texture.pbr.loader;

import net.coderbot.iris.vendored.NativeImage;
import org.apache.commons.lang3.tuple.Pair;
import net.coderbot.iris.Iris;
import net.coderbot.iris.mixin.texture.TextureAtlasAccessor;
import net.coderbot.iris.texture.TextureInfoCache;
import net.coderbot.iris.texture.TextureInfoCache.TextureInfo;
import net.coderbot.iris.texture.format.TextureFormat;
import net.coderbot.iris.texture.format.TextureFormatLoader;
import net.coderbot.iris.texture.mipmap.ChannelMipmapGenerator;
import net.coderbot.iris.texture.mipmap.CustomMipmapGenerator;
import net.coderbot.iris.texture.mipmap.LinearBlendFunction;
import net.coderbot.iris.texture.pbr.PBRAtlasTexture;
import net.coderbot.iris.texture.pbr.PBRSpriteHolder;
import net.coderbot.iris.texture.pbr.PBRType;
import net.coderbot.iris.texture.pbr.TextureAtlasSpriteExtension;
import net.coderbot.iris.texture.util.ImageManipulationUtil;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.data.AnimationMetadataSection;
import net.minecraft.util.ResourceLocation;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import org.jetbrains.annotations.Nullable;

import java.io.FileNotFoundException;
import java.io.IOException;

public class AtlasPBRLoader implements PBRTextureLoader<TextureMap> {
    public static final ChannelMipmapGenerator LINEAR_MIPMAP_GENERATOR = new ChannelMipmapGenerator(
            LinearBlendFunction.INSTANCE,
            LinearBlendFunction.INSTANCE,
            LinearBlendFunction.INSTANCE,
            LinearBlendFunction.INSTANCE
    );

    protected static int fetchAtlasMipLevel(TextureMap atlas) {
        TextureAtlasSprite missingSprite = atlas.getAtlasSprite(TextureMap.LOCATION_MISSING_TEXTURE.toString());
        return 0;
    }

    @Override
    public void load(TextureMap atlas, IResourceManager resourceManager, PBRTextureConsumer pbrTextureConsumer) {
        int mipLevel = fetchAtlasMipLevel(atlas);
        int atlasWidth = 256;
        int atlasHeight = 256;

        PBRAtlasTexture normalAtlas = null;
        PBRAtlasTexture specularAtlas = null;
        for (TextureAtlasSprite sprite : ((TextureAtlasAccessor) atlas).getTexturesByName().values()) {
            TextureAtlasSprite normalSprite = createPBRSprite(sprite, resourceManager, atlas, atlasWidth, atlasHeight, mipLevel, PBRType.NORMAL);
            TextureAtlasSprite specularSprite = createPBRSprite(sprite, resourceManager, atlas, atlasWidth, atlasHeight, mipLevel, PBRType.SPECULAR);
            if (normalSprite != null) {
                if (normalAtlas == null) {
                    normalAtlas = new PBRAtlasTexture(atlas, PBRType.NORMAL);
                }
                normalAtlas.addSprite(normalSprite);
                PBRSpriteHolder pbrSpriteHolder = ((TextureAtlasSpriteExtension) sprite).getOrCreatePBRHolder();
                pbrSpriteHolder.setNormalSprite(normalSprite);
            }
            if (specularSprite != null) {
                if (specularAtlas == null) {
                    specularAtlas = new PBRAtlasTexture(atlas, PBRType.SPECULAR);
                }
                specularAtlas.addSprite(specularSprite);
                PBRSpriteHolder pbrSpriteHolder = ((TextureAtlasSpriteExtension) sprite).getOrCreatePBRHolder();
                pbrSpriteHolder.setSpecularSprite(specularSprite);
            }
        }

        if (normalAtlas != null) {
            if (normalAtlas.tryUpload(atlasWidth, atlasHeight, mipLevel)) {
                pbrTextureConsumer.acceptNormalTexture(normalAtlas);
            }
        }
        if (specularAtlas != null) {
            if (specularAtlas.tryUpload(atlasWidth, atlasHeight, mipLevel)) {
                pbrTextureConsumer.acceptSpecularTexture(specularAtlas);
            }
        }
    }

    @Nullable
    protected TextureAtlasSprite createPBRSprite(TextureAtlasSprite sprite, IResourceManager resourceManager, TextureMap atlas, int atlasWidth, int atlasHeight, int mipLevel, PBRType pbrType) {
        String spriteName = sprite.getIconName();
        ResourceLocation pbrImageLocation = pbrType.appendToFileLocation(new ResourceLocation(spriteName));

        TextureAtlasSprite pbrSprite = null;
        try (IResource resource = resourceManager.getResource(pbrImageLocation)) {
            NativeImage nativeImage = NativeImage.read(resource.getInputStream());
            if (nativeImage == null) {
                return null;
            }

            int frameWidth = nativeImage.getWidth();
            int frameHeight = nativeImage.getHeight();
            int targetFrameWidth = sprite.getIconWidth();
            int targetFrameHeight = sprite.getIconHeight();
            if (frameWidth != targetFrameWidth || frameHeight != targetFrameHeight) {
                int imageWidth = nativeImage.getWidth();
                int imageHeight = nativeImage.getHeight();

                int targetImageWidth = imageWidth / frameWidth * targetFrameWidth;
                int targetImageHeight = imageHeight / frameHeight * targetFrameHeight;

                NativeImage scaledImage;
                if (targetImageWidth % imageWidth == 0 && targetImageHeight % imageHeight == 0) {
                    scaledImage = ImageManipulationUtil.scaleNearestNeighbor(nativeImage, targetImageWidth, targetImageHeight);
                } else {
                    scaledImage = ImageManipulationUtil.scaleBilinear(nativeImage, targetImageWidth, targetImageHeight);
                }
                nativeImage.close();
                nativeImage = scaledImage;

                frameWidth = targetFrameWidth;
                frameHeight = targetFrameHeight;
            }

            ResourceLocation pbrSpriteName = new ResourceLocation(spriteName + pbrType.getSuffix());
            pbrSprite = new PBRTextureAtlasSprite(atlas, pbrSpriteName, frameWidth, frameHeight, mipLevel, atlasWidth, atlasHeight, 0, 0, nativeImage);
            syncAnimation(sprite, pbrSprite);
        } catch (FileNotFoundException e) {
            //
        } catch (RuntimeException e) {
            Iris.logger.error("Unable to parse metadata from {} : {}", pbrImageLocation, e);
        } catch (IOException e) {
            Iris.logger.error("Unable to load {} : {}", pbrImageLocation, e);
        }

        return pbrSprite;
    }

    protected void syncAnimation(TextureAtlasSprite source, TextureAtlasSprite target) {
        if (!source.hasAnimationMetadata() || !target.hasAnimationMetadata()) {
            return;
        }
    }

    public static class PBRTextureAtlasSprite extends TextureAtlasSprite implements CustomMipmapGenerator.Provider {
        protected PBRTextureAtlasSprite(TextureMap atlas, ResourceLocation name, int width, int height, int mipLevel, int atlasWidth, int atlasHeight, int x, int y, NativeImage nativeImage) {
            super(name.toString());
        }

        @Override
        public CustomMipmapGenerator getMipmapGenerator(Object info, int atlasWidth, int atlasHeight) {
            TextureFormat format = TextureFormatLoader.getFormat();
            if (format != null) {
                CustomMipmapGenerator generator = format.getMipmapGenerator(PBRType.NORMAL);
                if (generator != null) {
                    return generator;
                }
            }
            return LINEAR_MIPMAP_GENERATOR;
        }
    }
}
