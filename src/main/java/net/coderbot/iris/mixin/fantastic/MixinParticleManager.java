package net.coderbot.iris.mixin.fantastic;

import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Sets;
import net.coderbot.iris.fantastic.IrisParticleRenderTypes;
import net.coderbot.iris.fantastic.ParticleRenderingPhase;
import net.coderbot.iris.fantastic.PhasedParticleManager;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.client.particle.ParticleRenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Map;
import java.util.Queue;
import java.util.Set;

/**
 * Extends the ParticleManager class to allow multiple phases of particle rendering.
 */
@Mixin(ParticleManager.class)
public class MixinParticleManager implements PhasedParticleManager {
    private static final Set<ParticleRenderType> OPAQUE_PARTICLE_RENDER_TYPES;

    static {
        OPAQUE_PARTICLE_RENDER_TYPES = ImmutableSet.of(
                IrisParticleRenderTypes.OPAQUE_TERRAIN,
                ParticleRenderType.PARTICLE_SHEET_OPAQUE,
                ParticleRenderType.PARTICLE_SHEET_LIT,
                ParticleRenderType.CUSTOM,
                ParticleRenderType.NO_RENDER
        );
    }

    @Unique
    private ParticleRenderingPhase phase = ParticleRenderingPhase.EVERYTHING;

    @Redirect(method = "renderParticles", at = @At(value = "INVOKE", target = "Ljava/util/Map;keySet()Ljava/util/Set;"), remap = false, require = 0)
    private Set<ParticleRenderType> iris$selectParticlesToRender(Map<ParticleRenderType, Queue<Object>> instance) {
        Set<ParticleRenderType> keySet = instance.keySet();

        if (phase == ParticleRenderingPhase.TRANSLUCENT) {
            return Sets.filter(keySet, type -> !OPAQUE_PARTICLE_RENDER_TYPES.contains(type));
        } else if (phase == ParticleRenderingPhase.OPAQUE) {
            return Sets.filter(keySet, type -> !type.equals(ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT));
        } else {
            return keySet;
        }
    }

    @Override
    public void setParticleRenderingPhase(ParticleRenderingPhase phase) {
        this.phase = phase;
    }
}
