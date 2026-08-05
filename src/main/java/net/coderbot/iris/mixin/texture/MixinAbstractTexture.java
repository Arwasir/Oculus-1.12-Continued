package net.coderbot.iris.mixin.texture;

import net.coderbot.iris.texture.TextureTracker;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractTexture.class)
public class MixinAbstractTexture {
    @Shadow
    protected int glTextureId;

    @Inject(method = "getGlTextureId", at = @At("RETURN"), require = 0)
    private void iris$afterGenerateId(CallbackInfoReturnable<Integer> cir) {
        TextureTracker.INSTANCE.trackTexture(glTextureId, (AbstractTexture) (Object) this);
    }
}