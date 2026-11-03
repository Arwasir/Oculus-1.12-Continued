package net.coderbot.iris.mixin.math;

/**
 * DEAD AND INTENTIONALLY INERT — do not re-register this class as a mixin, and do not give it
 * a {@code @Mixin} annotation again.
 *
 * <p>This used to be a duck-typing accessor mixin that added
 * {@link net.coderbot.iris.shadows.Matrix4fAccess} to
 * {@link net.coderbot.iris.compat.sodium.wrapper.math.Matrix4f} (then a field-based matrix with
 * {@code m00..m33}) by shadowing those fields. The wrapper was later rewritten to wrap a
 * {@code net.coderbot.iris.vendored.joml.Matrix4f} delegate and no longer has any of those
 * fields, so this mixin can never apply — and it was in fact never registered in any mixin
 * config, which is why nothing noticed.</p>
 *
 * <p>It surfaced on 2026-10-17: the first real shadow-pass execution crashed with
 * {@code ClassCastException: Matrix4f cannot be cast to Matrix4fAccess} at
 * {@code ShadowRenderer.java:517} ({@code renderShadows} is only now actually called). The
 * wrapper now implements {@link net.coderbot.iris.shadows.Matrix4fAccess} directly
 * ({@code copyFromArray} / {@code copyIntoArray} / {@code convertToJOML}).</p>
 */
final class MixinMatrix4f {
    private MixinMatrix4f() {
    }
}
