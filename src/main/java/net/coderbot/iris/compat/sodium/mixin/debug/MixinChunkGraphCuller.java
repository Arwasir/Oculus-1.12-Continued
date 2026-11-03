package net.coderbot.iris.compat.sodium.mixin.debug;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.coderbot.iris.Iris;
import net.coderbot.iris.shadows.ShadowRenderingState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * TEMPORARY diagnostic probe (cleanup entry in docs/agent-handoff.md).
 *
 * <p>Question: with Complementary the chunks submitted at 128+ blocks sit <b>behind</b> the camera,
 * while with BSL and Sildur's they sit in front, at the same world position and the same yaw.
 * That is not terrain - two different projections of the list on one frame. The list is produced
 * here, so this probe prints, for the same direction x distance bins as
 * {@code [MDRAW-BINS]}:</p>
 *
 * <ul>
 *     <li>the exact class of the frustum the culler was handed - if the shadow-culling frustum
 *     leaks into the main pass, the class name says so in one line, and that would explain why
 *     only packs that build an advanced/box shadow frustum show the defect;</li>
 *     <li>the bins, so the list can be compared against what the backend then submits;</li>
 *     <li>whether the pass is the shadow pass, and the camera yaw the bins relate to.</li>
 * </ul>
 *
 * <p>Kill criteria, stated before the run: a main-pass sample whose {@code frustum} is anything
 * other than {@code net.minecraft.client.renderer.culling.Frustum} proves the shadow frustum is
 * leaking; a main-pass sample with a vanilla frustum whose front octants are already empty proves
 * the BFS/occlusion data is dropping them instead, and the frustum is exonerated.</p>
 *
 * <p>Design note: visibility is sampled through the public {@code isSectionVisible} over a fixed
 * grid instead of reading the returned list, so the probe shadows no private fields and cannot
 * fail to apply for a field-name reason. Sampling only happens once per 5 s.</p>
 */
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.chunk.cull.graph.ChunkGraphCuller", remap = false)
public class MixinChunkGraphCuller {
    private static final String[] IRIS$CULL_DIRS = {"N(-Z)", "NW", "W(-X)", "SW", "S(+Z)", "SE", "E(+X)", "NE"};
    private static long iris$cullLastLogMain;
    private static long iris$cullLastLogShadow;

    @Inject(method = "computeVisible", at = @At("RETURN"), remap = false)
    private void iris$cullReport(net.minecraft.util.math.Vec3d cameraPos,
                                 me.jellysquid.mods.sodium.client.util.math.FrustumExtended frustum,
                                 int frame, boolean spectator, CallbackInfoReturnable<IntArrayList> cir) {
        long now = System.currentTimeMillis();
        boolean shadowPass = ShadowRenderingState.areShadowsCurrentlyBeingRendered();
        long last = shadowPass ? iris$cullLastLogShadow : iris$cullLastLogMain;

        if (now - last < 5000L) {
            return;
        }

        if (shadowPass) {
            iris$cullLastLogShadow = now;
        } else {
            iris$cullLastLogMain = now;
        }

        int camChunkX = ((int) Math.floor(cameraPos.x)) >> 4;
        int camChunkY = ((int) Math.floor(cameraPos.y)) >> 4;
        int camChunkZ = ((int) Math.floor(cameraPos.z)) >> 4;

        int radius = 20;
        int total = 0;
        int[] chunks = new int[32];

        me.jellysquid.mods.sodium.client.render.chunk.cull.graph.ChunkGraphCuller culler =
                (me.jellysquid.mods.sodium.client.render.chunk.cull.graph.ChunkGraphCuller) (Object) this;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                // Corner offset, exactly how the backend feeds pushChunkDrawParams.
                float ox = (float) (((camChunkX + dx) << 4) - cameraPos.x);
                float oz = (float) (((camChunkZ + dz) << 4) - cameraPos.z);
                int bin = (iris$cullOctant(ox, oz) * 4) + iris$cullBand(ox, oz);
                int found = 0;

                for (int dy = 0; dy < 16; dy++) {
                    if (culler.isSectionVisible(camChunkX + dx, dy, camChunkZ + dz)) {
                        found++;
                    }
                }

                chunks[bin] += found;
                total += found;
            }
        }

        net.minecraft.entity.Entity viewEntity = net.minecraft.client.Minecraft.getMinecraft().getRenderViewEntity();
        float yaw = viewEntity == null ? Float.NaN : viewEntity.rotationYaw;

        // Direct orientation test, independent of the bins: a point 96 blocks in front of the
        // camera must be inside the frustum, a point 96 blocks behind it must not be. If the
        // main pass reports front=false back=true, the frustum itself is wrong; if front=true,
        // the frustum is fine and the visible list is dropping chunks instead.
        boolean front = false;
        boolean back = false;

        if (!Float.isNaN(yaw) && frustum instanceof net.minecraft.client.renderer.culling.Frustum) {
            double dx = -Math.sin(Math.toRadians(yaw));
            double dz = Math.cos(Math.toRadians(yaw));
            double px = cameraPos.x;
            double py = cameraPos.y;
            double pz = cameraPos.z;

            net.minecraft.client.renderer.culling.Frustum vanillaFrustum =
                    (net.minecraft.client.renderer.culling.Frustum) frustum;

            front = vanillaFrustum.isBoxInFrustum(px + dx * 96.0 - 8.0, py - 8.0, pz + dz * 96.0 - 8.0,
                    px + dx * 96.0 + 8.0, py + 8.0, pz + dz * 96.0 + 8.0);
            back = vanillaFrustum.isBoxInFrustum(px - dx * 96.0 - 8.0, py - 8.0, pz - dz * 96.0 - 8.0,
                    px - dx * 96.0 + 8.0, py + 8.0, pz - dz * 96.0 + 8.0);
        }

        StringBuilder bins = new StringBuilder(160);
        for (int octant = 0; octant < 8; octant++) {
            if (octant > 0) {
                bins.append(' ');
            }
            bins.append(IRIS$CULL_DIRS[octant]).append('=');
            for (int band = 0; band < 4; band++) {
                if (band > 0) {
                    bins.append('/');
                }
                bins.append(chunks[(octant * 4) + band]);
            }
        }

        Iris.logger.info("[CULL] frame={} shadow={} yaw={} camY={} tp={} chunks=({},{},{}) total={} list={} front={} back={} swaps={} id={} frustum={} | {}",
                frame, shadowPass, yaw, cameraPos.y,
                net.minecraft.client.Minecraft.getMinecraft().gameSettings.thirdPersonView,
                camChunkX, camChunkY, camChunkZ, total,
                cir.getReturnValue() == null ? -1 : cir.getReturnValue().size(),
                front, back,
                net.coderbot.iris.compat.sodium.impl.shadow_map.SwapDebug.count,
                System.identityHashCode(frustum),
                frustum == null ? "null" : frustum.getClass().getName(),
                bins);
    }

    private static int iris$cullOctant(float x, float z) {
        double angle = Math.toDegrees(Math.atan2((double) x, (double) z));
        int octant = ((int) Math.floor((angle + 180.0) / 45.0)) % 8;

        return octant < 0 ? octant + 8 : octant;
    }

    private static int iris$cullBand(float x, float z) {
        int band = (int) (Math.sqrt(((double) x * x) + ((double) z * z)) / 64.0);

        return band > 3 ? 3 : band;
    }
}
