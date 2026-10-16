package net.coderbot.iris.pipeline;

/**
 * 2026-10-13 (overlay defer): cross-mixin flag that must NOT live in a mixin
 * class — MixinLevelRenderer referencing MixinScreenEffectRenderer caused
 * IllegalClassLoadError/NoClassDefFoundError at load (log 18:55:02).
 * Mixins never reference each other in code; they rendezvous here.
 *
 * 2026-10-16 (replay flag): MixinLevelRenderer re-runs ItemRenderer.renderOverlays
 * after finalize to draw the deferred overlays. MixinScreenEffectRenderer must not
 * defer during that replay — it would set pendingOverlays again every frame and the
 * replay would never stop. isReplaying() marks that window.
 */
public final class PendingScreenOverlays {
    private static boolean pendingOverlays = false;
    private static boolean replaying = false;

    private PendingScreenOverlays() {
    }

    public static void defer() {
        pendingOverlays = true;
    }

    public static boolean take() {
        boolean pending = pendingOverlays;
        pendingOverlays = false;
        return pending;
    }

    public static boolean isReplaying() {
        return replaying;
    }

    public static void beginReplay() {
        replaying = true;
    }

    public static void endReplay() {
        replaying = false;
    }
}
