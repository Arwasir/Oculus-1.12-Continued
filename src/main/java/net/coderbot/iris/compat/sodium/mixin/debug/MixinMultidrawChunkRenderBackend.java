package net.coderbot.iris.compat.sodium.mixin.debug;

import me.jellysquid.mods.sodium.client.render.chunk.backends.multidraw.ChunkDrawCallBatcher;
import me.jellysquid.mods.sodium.client.render.chunk.backends.multidraw.ChunkDrawParamsVector;
import net.coderbot.iris.Iris;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * TEMPORARY diagnostic probe (cleanup entry in docs/agent-handoff.md).
 *
 * <p>Symptom under investigation: one world-relative sector renders only 1-4 chunks, far from the
 * player, in a fixed compass direction; moving up renders more of it. The render list size
 * ({@code [CHUNKGRAPH] main visible}), the draw count ({@code [DRAW COUNT]}), and the GL state at
 * draw time ({@code [ATLAS BIND]}: valid VAO/VBO/program, {@code err=0}) are all normal, and the
 * SOLID debug view proves submitted geometry reaches the raster with valid positions.</p>
 *
 * <p>Four world quadrants were too coarse to see a localized hole: a sector missing 30 of 700
 * chunks still leaves every quadrant with hundreds of thousands of vertices. This probe therefore
 * bins the submitted chunks by <b>direction x distance</b> - 8 compass octants x 4 bands of 64
 * blocks - which is exactly the shape of the report ("1-4 chunks far away in one direction").</p>
 *
 * <p>It also reports the octant the camera is looking at, because otherwise the table cannot be
 * matched to what is on screen. Both chunks and vertices are binned, so "chunk is present but has
 * no vertices" is distinguishable from "chunk was never submitted".</p>
 *
 * <p>Instrument design: the two redirects below are on single call sites (one
 * {@code pushChunkDrawParams} per chunk, followed by one {@code addIndirectDrawCall} per visible
 * face for that same chunk), so no call-ordinal assumptions are involved. Nothing is modified:
 * both redirects call through to the original.</p>
 */
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.chunk.backends.multidraw.MultidrawChunkRenderBackend", remap = false)
public class MixinMultidrawChunkRenderBackend {
    /** Flattened 8 octants x 4 distance bands: index = octant * 4 + band. */
    @Unique
    private static final String[] IRIS$MD_DIRS = {"N(-Z)", "NW", "W(-X)", "SW", "S(+Z)", "SE", "E(+X)", "NE"};
    @Unique
    private static final int IRIS$MD_BAND_WIDTH = 64;

    @Unique
    private static long iris$mdWindowMain = 0L;
    @Unique
    private static long iris$mdWindowShadow = 0L;
    @Unique
    private static int iris$mdBudgetMain = 0;
    @Unique
    private static int iris$mdBudgetShadow = 0;

    @Unique
    private final int[] iris$mdBinChunks = new int[32];
    @Unique
    private final long[] iris$mdBinVerts = new long[32];
    @Unique
    private int iris$mdBin = 0;
    @Unique
    private long iris$mdTotalVerts;
    @Unique
    private int iris$mdParts;
    @Unique
    private int iris$mdZeroParts;
    @Unique
    private int iris$mdChunks;
    @Unique
    private float iris$mdMinX;
    @Unique
    private float iris$mdMaxX;
    @Unique
    private float iris$mdMinZ;
    @Unique
    private float iris$mdMaxZ;

    @Inject(method = "setupDrawBatches", at = @At("HEAD"), remap = false)
    private void iris$mdBegin(CallbackInfo ci) {
        // Called once per terrain pass; the aggregates describe the pass that just started.
        java.util.Arrays.fill(iris$mdBinChunks, 0);
        java.util.Arrays.fill(iris$mdBinVerts, 0L);
        iris$mdBin = 0;
        iris$mdTotalVerts = 0L;
        iris$mdParts = 0;
        iris$mdZeroParts = 0;
        iris$mdChunks = 0;
        iris$mdMinX = Float.MAX_VALUE;
        iris$mdMaxX = -Float.MAX_VALUE;
        iris$mdMinZ = Float.MAX_VALUE;
        iris$mdMaxZ = -Float.MAX_VALUE;
    }

    /**
     * Called exactly once per chunk, with all three camera-relative offsets at hand. Establishes the
     * bin that the following {@code addIndirectDrawCall} calls belong to.
     */
    @Redirect(method = "setupDrawBatches", remap = false,
            at = @At(value = "INVOKE",
                    target = "Lme/jellysquid/mods/sodium/client/render/chunk/backends/multidraw/ChunkDrawParamsVector;pushChunkDrawParams(FFF)V"))
    private void iris$mdCaptureChunk(ChunkDrawParamsVector vector, float x, float y, float z) {
        iris$mdBin = (iris$mdOctant(x, z) * 4) + iris$mdBand(x, z);
        iris$mdBinChunks[iris$mdBin]++;
        iris$mdChunks++;

        if (x < iris$mdMinX) iris$mdMinX = x;
        if (x > iris$mdMaxX) iris$mdMaxX = x;
        if (z < iris$mdMinZ) iris$mdMinZ = z;
        if (z > iris$mdMaxZ) iris$mdMaxZ = z;

        vector.pushChunkDrawParams(x, y, z);
    }

    /** {@code count} is the slice length in vertices for one face of the current chunk. */
    @Redirect(method = "setupDrawBatches", remap = false,
            at = @At(value = "INVOKE",
                    target = "Lme/jellysquid/mods/sodium/client/render/chunk/backends/multidraw/ChunkDrawCallBatcher;addIndirectDrawCall(IIII)V"))
    private void iris$mdCaptureCommand(ChunkDrawCallBatcher batcher, int first, int count, int baseInstance, int instanceCount) {
        iris$mdTotalVerts += count;
        iris$mdBinVerts[iris$mdBin] += count;
        iris$mdParts++;
        if (count <= 0) {
            iris$mdZeroParts++;
        }

        batcher.addIndirectDrawCall(first, count, baseInstance, instanceCount);
    }

    /**
     * Compass octant of a camera-relative chunk offset. 0 = N (-Z), then counter-clockwise in the
     * order of {@link #IRIS$MD_DIRS}; 2 = W (-X), 4 = S (+Z), 6 = E (+X).
     */
    @Unique
    private static int iris$mdOctant(float x, float z) {
        double angle = Math.toDegrees(Math.atan2((double) x, (double) z));
        int octant = ((int) Math.floor((angle + 180.0) / 45.0)) % 8;

        return octant < 0 ? octant + 8 : octant;
    }

    /** Distance band: 0 = 0-63 blocks, 1 = 64-127, 2 = 128-191, 3 = 192+. */
    @Unique
    private static int iris$mdBand(float x, float z) {
        int band = (int) (Math.sqrt(((double) x * x) + ((double) z * z)) / IRIS$MD_BAND_WIDTH);

        return band > 3 ? 3 : band;
    }

    @Inject(method = "setupDrawBatches", at = @At("RETURN"), remap = false)
    private void iris$mdReport(CallbackInfo ci) {
        boolean shadow = net.coderbot.iris.shadows.ShadowRenderingState.areShadowsCurrentlyBeingRendered();

        // TEMPORARY PROBE 2026-11-14 [SHADOWDRAW]: up to this date the shadow pass was deliberately
        // excluded here (`chunks < 300`), so the number of chunk parts the shadow pass submits has
        // never been measured. [SHADOWGRID] shows the map empty at 19-22 of 25 raycast ground points
        // around the player, while [CULL] says the shadow culler returns the full 33x33x16 box and
        // [SHADOWMAP] says the nearest texel in the map is ~83 blocks in front of the shadow camera.
        // The list is therefore not obviously empty; what is unmeasured is what the draw submits.
        // Kill criteria, stated before the run:
        //   shadow chunks >= 300 spread over every octant with |x|,|z| up to ~256 and nonzero band 0
        //     -> the shadow draw submits the box; the chunk list is NOT the defect and the map's hole
        //        has to come from rasterisation/depth, not from what was handed to the backend;
        //   shadow chunks biased to one side, band 0 at zero, or chunks == 0
        //     -> the draw is reading a different list than the culler produced (main-pass list, stale
        //        list, or no list), and the source of the swap has to be found;
        //   u_ModelScale != the main pass's value or 0
        //     -> the pack's own round trip is fine but the vertex scale collapses/stretches the
        //        chunk geometry inside the shadow map, which matches "stretched" directly.
        //
        // Result 2026-11-14 13:22 (first session with this probe): the third branch is killed -
        // ms was 1/2048 in the shadow pass and 1/2048 in the main pass of the same frame.
        // The first two branches are still open and were measured at chunks=0 (world still empty,
        // 1 s after join) and chunks=64 vs [MDRAW] chunks=303 with five of eight octants at zero.
        // [CHUNKGRAPH] reported shadow visible=337, so the open question is exactly how many
        // entries the per-pass ChunkRenderList holds when the draw runs; [SHADOWLAYERS] answers it.
        if (!shadow && iris$mdChunks < 300) {
            return;
        }

        long now = System.currentTimeMillis();
        long windowStart = shadow ? iris$mdWindowShadow : iris$mdWindowMain;

        // 2026-11-14: a single line per 5 s window made `chunks` ambiguous, because the shadow pass
        // calls setupDrawBatches once per terrain layer (solid, cutout, translucent) and only the
        // first call after the window opened was printed. A small per-window budget prints the whole
        // frame's layers in order, then closes the window again - one global timer per pass kind.
        if (now - windowStart >= 5000L) {
            if (shadow) {
                iris$mdWindowShadow = now;
                iris$mdBudgetShadow = 3;
            } else {
                iris$mdWindowMain = now;
                iris$mdBudgetMain = 3;
            }
        }

        int budget;

        if (shadow) {
            budget = iris$mdBudgetShadow;
            iris$mdBudgetShadow = budget - 1;
        } else {
            budget = iris$mdBudgetMain;
            iris$mdBudgetMain = budget - 1;
        }

        if (budget <= 0) {
            return;
        }

        // Without the camera orientation the table cannot be matched to what is on screen.
        // Use the render view entity, the same one SodiumWorldRenderer.updateChunks culls with.
        net.minecraft.entity.Entity viewEntity = net.minecraft.client.Minecraft.getMinecraft().getRenderViewEntity();
        float yaw = viewEntity == null ? Float.NaN : viewEntity.rotationYaw;
        float pitch = viewEntity == null ? Float.NaN : viewEntity.rotationPitch;
        double camY = viewEntity == null ? Double.NaN : viewEntity.posY;

        // View direction: x = -sin(yaw), z = cos(yaw), so the bearing is -yaw in this octant system.
        String facing = "?";
        if (!Float.isNaN(yaw)) {
            float wrapped = (((yaw + 180.0F) % 360.0F) + 360.0F) % 360.0F - 180.0F;
            facing = IRIS$MD_DIRS[iris$mdOctant((float) -Math.sin(Math.toRadians(wrapped)),
                    (float) Math.cos(Math.toRadians(wrapped)))];
        }

        // 2026-11-14: u_ModelScale was read back here through glGetUniform into a 1-float direct
        // buffer. That question is answered and the read is gone: the very first run produced
        // `ms=4.8828125E-4` (== 1/2048) in BOTH passes - [SHADOWDRAW] prog=119 chunks=0 and, in the
        // same frame, [MDRAW] prog=122 chunks=303 - so the pack's vertex scale is the same value the
        // main pass uses and the "chunks stretched by a collapsed scale" branch is killed. It is not
        // worth keeping a raw uniform query inside Sodium's managed-code draw path for a constant.
        int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        StringBuilder chunkBins = new StringBuilder(160);
        StringBuilder vertBins = new StringBuilder(200);

        for (int octant = 0; octant < 8; octant++) {
            if (octant > 0) {
                chunkBins.append(' ');
                vertBins.append(' ');
            }

            chunkBins.append(IRIS$MD_DIRS[octant]).append('=');
            vertBins.append(IRIS$MD_DIRS[octant]).append('=');

            for (int band = 0; band < 4; band++) {
                if (band > 0) {
                    chunkBins.append('/');
                    vertBins.append('/');
                }

                chunkBins.append(iris$mdBinChunks[(octant * 4) + band]);
                vertBins.append(iris$mdBinVerts[(octant * 4) + band]);
            }
        }

        String tag = shadow ? "[SHADOWDRAW]" : "[MDRAW]";

        Iris.logger.info(tag + " prog={} shadow={} chunks={} verts={} parts={} zeroParts={}"
                        + " facing={} yaw={} pitch={} camY={} x=[{},{}] z=[{},{}]",
                program, shadow,
                iris$mdChunks, iris$mdTotalVerts,
                iris$mdParts, iris$mdZeroParts,
                facing, yaw, pitch, camY,
                iris$mdMinX, iris$mdMaxX, iris$mdMinZ, iris$mdMaxZ);

        // Bands per direction: 0-63 / 64-127 / 128-191 / 192+ blocks.
        Iris.logger.info((shadow ? "[SHADOWDRAW-BINS] chunks {}" : "[MDRAW-BINS] chunks {}"), chunkBins);
        Iris.logger.info((shadow ? "[SHADOWDRAW-BINS] verts  {}" : "[MDRAW-BINS] verts  {}"), vertBins);
    }
}
