package net.coderbot.iris.compat.sodium.impl.shadow_map;

/**
 * TEMPORARY diagnostic counter (cleanup entry in docs/agent-handoff.md).
 *
 * <p>Counts {@code iris$swapVisibilityState()} calls. Main and shadow passes must swap in pairs:
 * an odd count at the end of the main pass means the main pass is looking at the shadow state.
 */
public final class SwapDebug {
    public static int count;

    private SwapDebug() {
    }
}
