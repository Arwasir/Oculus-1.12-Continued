package net.coderbot.iris.shaderpack;

/**
 * The four states of the {@code shadow.culling} directive.
 *
 * <p>This is deliberately an enum, not a boolean. {@code shadow.culling} is not a boolean key in
 * OptiFine: the accepted values are {@code true}, {@code false} and {@code reversed}
 * ({@code false} additionally disables culling altogether, which OptiFine calls "distance only").
 * The port used to parse it through a boolean handler, so every pack that declared
 * {@code reversed} was rejected with "Unexpected value for boolean key shadow.culling" and
 * silently fell back to the distance-only box.</p>
 *
 * <p>Ported from modern Oculus, {@code net.irisshaders.iris.shaderpack.properties.ShadowCullState},
 * which has the same four states. The mapping of the text values is in
 * {@link ShaderProperties} and follows that class exactly:</p>
 *
 * <ul>
 *     <li>{@code DEFAULT} - the directive is absent; advanced culling, unless voxelization is detected.</li>
 *     <li>{@code ADVANCED} - {@code true}; the camera-frustum-derived {@code AdvancedShadowCullingFrustum}.</li>
 *     <li>{@code REVERSED} - {@code reversed}; {@code ReversedAdvancedShadowCullingFrustum}.</li>
 *     <li>{@code DISTANCE} - {@code false}; no frustum culling, a distance-only box.</li>
 * </ul>
 */
public enum ShadowCullState {
    DEFAULT,
    ADVANCED,
    REVERSED,
    DISTANCE
}
