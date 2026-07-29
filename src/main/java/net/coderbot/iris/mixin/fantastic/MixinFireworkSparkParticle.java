package net.coderbot.iris.mixin.fantastic;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.client.particle.ParticleSimpleAnimated;
import net.coderbot.iris.compat.sodium.wrapper.vertex.PoseStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(targets = "net.minecraft.client.particle.FireworkParticles$SparkParticle")
public abstract class MixinFireworkSparkParticle extends ParticleSimpleAnimated {
    private MixinFireworkSparkParticle(net.minecraft.world.World world, double x, double y, double z, int combined, int particleScale, ParticleManager emitter) {
        super(world, x, y, z, combined, particleScale, 0.0F);
    }

    @Override
    public int getFXLayer() {
        return 1;
    }
}
