package net.coderbot.iris.mixin.sky;

/**
 * DEAD AND INTENTIONALLY INERT — do not re-register this class as a mixin, and do not give it
 * a {@code @Mixin} annotation again.
 *
 * <p>This was a verbatim port of the upstream 1.16.5 sun/moon toggle against the modern
 * {@code net.minecraft.client.renderer.LevelRenderer}. That class does not exist in 1.12.2 —
 * confirmed over the whole MCP tree — vanilla draws the sky, sun and moon in
 * {@code RenderGlobal.renderSky(FI)V}. The only reason this file ever compiled is our vendored
 * stub {@code net.minecraft.client.renderer.LevelRenderer}, which ships inside the jar for
 * sodium-compat purposes and is never executed; even if registered this mixin could never fire.
 * It was in fact never registered in any mixin config (sweep 2026-10-17), and it floods every
 * build with annotation-processor warnings (unresolvable {@code SUN_LOCATION} /
 * {@code MOON_LOCATION} slices).</p>
 *
 * <p>Superseded by {@link MixinRenderGlobal_SunMoonToggle}, which hooks the real 1.12.2 path
 * (descriptor-pinned {@code renderSky(FI)V} since 2026-10-18).</p>
 */
final class MixinLevelRenderer_SunMoonToggle {
    private MixinLevelRenderer_SunMoonToggle() {
    }
}
