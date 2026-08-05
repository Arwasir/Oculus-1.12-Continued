package net.coderbot.iris.mixin;

import net.minecraft.client.renderer.GlStateManager;
import net.coderbot.iris.gl.sampler.SamplerLimits;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * 1.12.2 GlStateManager.<clinit> sizes its texture-unit tracking arrays with a hardcoded literal 8:
 *
 * <pre>
 *   bipush 8  (ordinal 0)  lightState = new BooleanState[8];        // GL light state, NOT texture units
 *   bipush 8  (ordinal 1)  loop bound  for (i = 0; i < 8; ...)      // lightState init loop
 *   bipush 8  (ordinal 2)  textureState = new TextureState[8];      // <-- the array indexed by activeTextureUnit
 *   bipush 8  (ordinal 3)  loop bound  for (j = 0; j < 8; ...)      // <-- textureState init loop
 * </pre>
 *
 * The shader pipeline drives texture units up to GL_MAX_TEXTURE_IMAGE_UNITS (32), so the textureState
 * array must be resized to match. Previously this mixin modified ordinals 0 and 1 (lightState), which
 * left textureState at 8: binding a sampler on unit >= 8 crashed with
 * ArrayIndexOutOfBoundsException: 8 in GlStateManager.bindTexture (first seen in the composite pass,
 * which binds colortex0-15+).
 */
@Mixin(GlStateManager.class)
public class MixinGlStateManager {
    @ModifyConstant(method = "<clinit>", constant = @Constant(intValue = 8, ordinal = 2), require = 1)
    private static int iris$increaseMaximumAllowedTextureUnitsArraySize(int existingValue) {
        return SamplerLimits.get().getMaxTextureUnits();
    }

    @ModifyConstant(method = "<clinit>", constant = @Constant(intValue = 8, ordinal = 3), require = 1)
    private static int iris$increaseMaximumAllowedTextureUnitsLoopBound(int existingValue) {
        return SamplerLimits.get().getMaxTextureUnits();
    }
}
