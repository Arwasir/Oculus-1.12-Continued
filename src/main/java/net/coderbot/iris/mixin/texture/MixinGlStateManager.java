package net.coderbot.iris.mixin.texture;

import net.minecraft.client.renderer.GlStateManager;
import net.coderbot.iris.texture.TextureInfoCache;
import net.coderbot.iris.texture.TextureTracker;
import net.coderbot.iris.texture.pbr.PBRTextureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.IntBuffer;

@Mixin(GlStateManager.class)
public class MixinGlStateManager {

    @Inject(method = "bindTexture", at = @At("TAIL"), require = 0)
    private static void iris$onBindTexture(int id, CallbackInfo ci) {
        TextureTracker.INSTANCE.onBindTexture(id);
    }

    @Inject(method = "glTexImage2D", at = @At("TAIL"), require = 0)
    private static void iris$onTexImage2D(int target, int level, int internalformat, int width, int height, int border,
                                          int format, int type, IntBuffer pixels, CallbackInfo ci) {
        TextureInfoCache.INSTANCE.onTexImage2D(target, level, internalformat, width, height, border, format, type, pixels);
    }

    @Inject(method = "deleteTexture", at = @At("TAIL"), require = 0)
    private static void iris$onDeleteTexture(int id, CallbackInfo ci) {
        TextureTracker.INSTANCE.onDeleteTexture(id);
        TextureInfoCache.INSTANCE.onDeleteTexture(id);
        PBRTextureManager.INSTANCE.onDeleteTexture(id);
    }
}
