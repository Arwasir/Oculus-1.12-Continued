package net.coderbot.iris.compat.sodium.mixin.shadow_map;

import me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer;
import me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderManager;
import net.coderbot.iris.Iris;
import net.coderbot.iris.compat.sodium.impl.shadow_map.SwappableChunkRenderManager;
import net.coderbot.iris.pipeline.ShadowRenderer;
import net.coderbot.iris.shadows.ShadowRenderingState;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.BlockRenderLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ensures that the state of the chunk render visibility graph gets properly swapped when in the shadow map pass,
 * because we must maintain one visibility graph for the shadow camera and one visibility graph for the player camera.
 * <p>
 * Also ensures that the visibility graph is always rebuilt in the shadow pass, since the shadow camera is generally
 * always moving.
 *
 * <p>2026-09-12 doctrine (restored 2026-09-27, R3): the injections below that swap
 * chunk-visibility state between the main and shadow passes are load-bearing and stay
 * {@code require = 1}. Without the swap, the shadow frustum's visibility overwrites the
 * main pass's list and chunks disappear behind the camera. At {@code require = 0} a
 * target that no longer matches Relictium fails silently and looks like a culling bug.
 * If the game refuses to start with a MixinApplyError naming one of these, that IS the
 * answer: update the target descriptor against Relictium's current source — do not
 * set it back to 0.</p>
 */
@Mixin(value = SodiumWorldRenderer.class, remap = false)
public class MixinSodiumWorldRenderer {
    @Shadow(remap = false)
    private ChunkRenderManager<?> chunkRenderManager;

    @Unique
    private boolean wasRenderingShadows = false;

    @Shadow(remap = false)
    private double lastCameraX, lastCameraY, lastCameraZ, lastCameraPitch, lastCameraYaw;

    @Unique
    private double iris$swapLastCameraX, iris$swapLastCameraY, iris$swapLastCameraZ,
            iris$swapLastCameraPitch, iris$swapLastCameraYaw;

    @Unique
    private void swapCachedCameraPositions() {
        double tmp;

        tmp = lastCameraX;
        lastCameraX = iris$swapLastCameraX;
        iris$swapLastCameraX = tmp;

        tmp = lastCameraY;
        lastCameraY = iris$swapLastCameraY;
        iris$swapLastCameraY = tmp;

        tmp = lastCameraZ;
        lastCameraZ = iris$swapLastCameraZ;
        iris$swapLastCameraZ = tmp;

        tmp = lastCameraPitch;
        lastCameraPitch = iris$swapLastCameraPitch;
        iris$swapLastCameraPitch = tmp;

        tmp = lastCameraYaw;
        lastCameraYaw = iris$swapLastCameraYaw;
        iris$swapLastCameraYaw = tmp;
    }

    @Unique
    private void iris$ensureStateSwapped() {
        if (!wasRenderingShadows && ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
            if (this.chunkRenderManager instanceof SwappableChunkRenderManager) {
                ((SwappableChunkRenderManager) this.chunkRenderManager).iris$swapVisibilityState();
                swapCachedCameraPositions();
            }

            wasRenderingShadows = true;
        } else if (wasRenderingShadows && !ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
            if (this.chunkRenderManager instanceof SwappableChunkRenderManager) {
                ((SwappableChunkRenderManager) this.chunkRenderManager).iris$swapVisibilityState();
                swapCachedCameraPositions();
            }

            wasRenderingShadows = false;
        }
    }

    @Inject(method = "updateChunks", at = @At("RETURN"), require = 1)
    private void iris$captureVisibleBlockEntities(Frustum frustum, float ticks, boolean hasForcedFrustum, int frame, boolean spectator, CallbackInfo ci) {
        if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
            ShadowRenderer.visibleBlockEntities.addAll(this.chunkRenderManager.getVisibleBlockEntities());
        }
    }

    // TEMPORARY probe (chunk graph, 2026-10-21): the shadow and main passes must each report their
    // own frame index and visible chunk count. Before the frame-index fix both used the same number,
    // so the main pass's BFS skipped every node the shadow pass had visited (C: 1/17424).
    // Expected after the fix: shadow frame >= 0x40000000, main frame small, main visible > 1.
    // Cleanup entry: docs/agent-handoff.md (TEMPORARY probes).
    @Unique
    private static long iris$lastChunkGraphLog;
    @Unique
    private static int iris$shadowGraphFrame = Integer.MIN_VALUE;
    @Unique
    private static int iris$shadowGraphVisible = -1;

    @Inject(method = "updateChunks", at = @At("RETURN"), require = 1)
    private void iris$logChunkGraph(Frustum frustum, float ticks, boolean hasForcedFrustum, int frame, boolean spectator, CallbackInfo ci) {
        int visible = this.chunkRenderManager == null ? -1 : this.chunkRenderManager.getVisibleChunkCount();

        if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
            iris$shadowGraphFrame = frame;
            iris$shadowGraphVisible = visible;
            return;
        }

        long now = System.currentTimeMillis();
        if (now - iris$lastChunkGraphLog >= 5000L) {
            iris$lastChunkGraphLog = now;
            Iris.logger.info("[CHUNKGRAPH] shadow frame=" + iris$shadowGraphFrame + " visible=" + iris$shadowGraphVisible
                    + " | main frame=" + frame + " visible=" + visible
                    + " total=" + (this.chunkRenderManager == null ? -1 : this.chunkRenderManager.getTotalSections())
                    + " forced=" + hasForcedFrustum
                    + " swaps=" + net.coderbot.iris.compat.sodium.impl.shadow_map.SwapDebug.count
                    + " frustum=" + (frustum == null ? "null" : frustum.getClass().getName())
                    + " id=" + System.identityHashCode(frustum));
        }
    }

    @Inject(method = "scheduleTerrainUpdate()V", remap = false,
            at = @At(value = "INVOKE",
                    target = "me/jellysquid/mods/sodium/client/render/chunk/ChunkRenderManager.markDirty ()V",
                    remap = false), require = 1)
    private void iris$ensureStateSwappedBeforeMarkDirty(CallbackInfo ci) {
        iris$ensureStateSwapped();
    }

    // note: inject after the reload() check, but before the markDirty() call. This injection point was chosen just
    //       because it's relatively solid and is in between those two calls.
    @Inject(method = "updateChunks", remap = false,
            at = @At(value = "FIELD",
                    target = "me/jellysquid/mods/sodium/client/render/SodiumWorldRenderer.lastCameraX : D",
                    ordinal = 0,
                    remap = false), require = 1)
    private void iris$ensureStateSwappedInUpdateChunks(Frustum frustum, float ticks, boolean hasForcedFrustum, int frame, boolean spectator, CallbackInfo ci) {
        iris$ensureStateSwapped();
    }

    @Redirect(method = "updateChunks", remap = false,
            at = @At(value = "FIELD",
                    target = "me/jellysquid/mods/sodium/client/render/SodiumWorldRenderer.lastCameraX : D",
                    ordinal = 0,
                    remap = false), require = 1)
    private double iris$forceChunkGraphRebuildInShadowPass(SodiumWorldRenderer worldRenderer) {
        if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
            // Returning NaN forces the comparison with the current camera to return false, making SodiumWorldRenderer
            // think that the chunk graph always needs to be rebuilt. This is generally true in the shadow map pass,
            // unless time is frozen.
            //
            // TODO: Detect when the sun/moon isn't moving
            return Double.NaN;
        } else {
            return lastCameraX;
        }
    }

    @Inject(method = "drawChunkLayer", remap = false, at = @At("HEAD"), require = 1)
    private void iris$beforeDrawChunkLayer(BlockRenderLayer renderLayer, double x, double y, double z, CallbackInfo ci) {
        iris$ensureStateSwapped();
    }
}
