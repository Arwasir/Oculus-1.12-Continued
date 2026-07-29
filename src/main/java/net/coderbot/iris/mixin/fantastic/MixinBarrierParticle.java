package net.coderbot.iris.mixin.fantastic;

import net.coderbot.iris.fantastic.IrisParticleRenderTypes;
import net.minecraft.client.particle.Barrier;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Barrier.class)
public abstract class MixinBarrierParticle extends Particle {
    protected MixinBarrierParticle() {
        super(null, 0, 0, 0);
    }

    @Inject(method = "getFXLayer", at = @At("HEAD"), cancellable = true)
    private void iris$overrideParticleRenderType(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(1);
    }
}
