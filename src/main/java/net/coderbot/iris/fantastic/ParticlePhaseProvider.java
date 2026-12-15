package net.coderbot.iris.fantastic;

/**
 * Optional per-particle classification hook for the MIXED particle ordering phase.
 *
 * <p>1.12.2 particles have no {@code ParticleRenderType}; the particle manager falls back to
 * classifying by {@code getFXLayer()} and {@code shouldDisableDepth()}. Terrain block particles
 * know their source block, so they implement this interface to decide opaque vs translucent
 * like modern Iris' {@code MixinTerrainParticle} does.</p>
 */
public interface ParticlePhaseProvider {
    boolean isOpaqueParticle();
}
