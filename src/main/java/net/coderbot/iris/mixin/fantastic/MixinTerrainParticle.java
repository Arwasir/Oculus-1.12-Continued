package net.coderbot.iris.mixin.fantastic;

import net.coderbot.iris.fantastic.ParticlePhaseProvider;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.particle.ParticleDigging;
import net.minecraft.util.BlockRenderLayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Classifies block digging/terrain particles for the MIXED particle ordering phase: particles
 * from blocks rendered in the translucent layer are translucent; solid/cutout blocks are opaque.
 * Mirrors modern Iris' MixinTerrainParticle, adapted to the 1.12.2 block render layer model.
 */
@Mixin(ParticleDigging.class)
public class MixinTerrainParticle implements ParticlePhaseProvider {
    @Shadow
    @Final
    private IBlockState sourceState;

    @Override
    public boolean isOpaqueParticle() {
        return this.sourceState.getBlock().getRenderLayer() != BlockRenderLayer.TRANSLUCENT;
    }
}
