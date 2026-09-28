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

    // 2026-09-27: all three hooks below are load-bearing for the PBR chain and
    // therefore require = 1 (was 0). A silent miss here is the prime suspect for
    // the black-normals bug: with the bind hook dead, TextureTracker never fires,
    // currentNormalTexture stays 0 and the `normals` sampler reads an empty unit
    // (== (-1,-1,-1) == black terrain on every PBR-sampling pack, BSL unaffected).
    // Doctrine (CloudsOverride crash 14:04): fail fast at startup with the exact
    // missing target in the crash report instead of debugging black pixels for a
    // week. Targets are stable vanilla methods (bindTexture/glTexImage2D/
    // deleteTexture), refmap entries verified in-jar after every build.
    @Inject(method = "bindTexture", at = @At("TAIL"), require = 1)
    private static void iris$onBindTexture(int id, CallbackInfo ci) {
        TextureTracker.INSTANCE.onBindTexture(id);
    }

    @Inject(method = "glTexImage2D", at = @At("TAIL"), require = 1)
    private static void iris$onTexImage2D(int target, int level, int internalformat, int width, int height, int border,
                                          int format, int type, IntBuffer pixels, CallbackInfo ci) {
        TextureInfoCache.INSTANCE.onTexImage2D(target, level, internalformat, width, height, border, format, type, pixels);
    }

    @Inject(method = "deleteTexture", at = @At("TAIL"), require = 1)
    private static void iris$onDeleteTexture(int id, CallbackInfo ci) {
        TextureTracker.INSTANCE.onDeleteTexture(id);
        TextureInfoCache.INSTANCE.onDeleteTexture(id);
        PBRTextureManager.INSTANCE.onDeleteTexture(id);
    }
}
