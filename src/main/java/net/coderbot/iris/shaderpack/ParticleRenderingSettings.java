package net.coderbot.iris.shaderpack;

import net.coderbot.iris.Iris;

/**
 * How particles are ordered relative to the deferred/translucent world passes.
 *
 * <p>Ported from modern Iris
 * {@code net.irisshaders.iris.shaderpack.properties.ParticleRenderingSettings} (the same enum
 * lives in the {@code shaderpack} package of this port because it has no {@code properties}
 * subpackage).</p>
 */
public enum ParticleRenderingSettings {
    UNSET,
    BEFORE,
    MIXED,
    AFTER;

    public static ParticleRenderingSettings fromString(String name) {
        try {
            return ParticleRenderingSettings.valueOf(name);
        } catch (IllegalArgumentException e) {
            Iris.logger.error("Invalid particle rendering settings! " + name);
            return ParticleRenderingSettings.UNSET;
        }
    }
}
