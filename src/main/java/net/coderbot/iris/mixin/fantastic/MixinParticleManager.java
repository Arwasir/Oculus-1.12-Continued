package net.coderbot.iris.mixin.fantastic;

import net.coderbot.iris.fantastic.ParticlePhaseProvider;
import net.coderbot.iris.fantastic.ParticleRenderingPhase;
import net.coderbot.iris.fantastic.PhasedParticleManager;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.ArrayDeque;
import java.util.Iterator;

/**
 * Extends the 1.12.2 ParticleManager with multiple particle rendering phases.
 *
 * <p>1.16+ Iris filters {@code Map<ParticleRenderType, Queue<Particle>>.keySet()}, but 1.12.2
 * particles live in the {@code fxLayers[4][2]} queues and have no render type. The two redirects
 * below filter the queues walked by vanilla {@code renderParticles} per current phase without
 * copying the vanilla rendering method. Every particle belongs to exactly one phase, so calling
 * {@code renderParticles} once with OPAQUE and once with TRANSLUCENT never double-renders.</p>
 */
@Mixin(ParticleManager.class)
public class MixinParticleManager implements PhasedParticleManager {
    @Unique
    private ParticleRenderingPhase phase = ParticleRenderingPhase.EVERYTHING;

    @Redirect(method = "renderParticles",
            at = @At(value = "INVOKE", target = "Ljava/util/ArrayDeque;isEmpty()Z", remap = false),
            require = 1)
    private boolean iris$selectNonEmptyQueue(ArrayDeque<Particle> queue) {
        if (phase == ParticleRenderingPhase.EVERYTHING) {
            return queue.isEmpty();
        }

        for (Particle particle : queue) {
            if (iris$shouldRender(particle)) {
                return false;
            }
        }

        return true;
    }

    @Redirect(method = "renderParticles",
            at = @At(value = "INVOKE", target = "Ljava/util/ArrayDeque;iterator()Ljava/util/Iterator;", remap = false),
            require = 1)
    private Iterator<Particle> iris$selectParticlesToRender(ArrayDeque<Particle> queue) {
        if (phase == ParticleRenderingPhase.EVERYTHING) {
            return queue.iterator();
        }

        return queue.stream().filter(this::iris$shouldRender).iterator();
    }

    @Unique
    private boolean iris$shouldRender(Particle particle) {
        boolean opaque = iris$isOpaque(particle);

        if (phase == ParticleRenderingPhase.OPAQUE) {
            return opaque;
        } else if (phase == ParticleRenderingPhase.TRANSLUCENT) {
            return !opaque;
        }

        return true;
    }

    /**
     * 1.12.2 has no ParticleRenderType, so this approximates the modern Iris classification:
     * layer 1 (block atlas / terrain sheet) and layer 3 (lit/custom sheet) correspond to the
     * opaque render types, while layer 0 (particles.png sheet) corresponds to the default
     * translucent particle sheet. Particles which disable depth writing are translucent as well.
     * Block particles additionally provide their source block layer through
     * {@link ParticlePhaseProvider}.
     */
    @Unique
    private static boolean iris$isOpaque(Particle particle) {
        if (particle instanceof ParticlePhaseProvider) {
            return ((ParticlePhaseProvider) particle).isOpaqueParticle();
        }

        int layer = particle.getFXLayer();

        if (layer == 1 || layer == 3) {
            return !particle.shouldDisableDepth();
        }

        return false;
    }

    @Override
    public void setParticleRenderingPhase(ParticleRenderingPhase phase) {
        this.phase = phase;
    }
}
