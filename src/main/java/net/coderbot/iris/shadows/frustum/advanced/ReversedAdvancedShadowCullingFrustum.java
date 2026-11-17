package net.coderbot.iris.shadows.frustum.advanced;

import net.coderbot.iris.shadows.frustum.BoxCuller;
import net.coderbot.iris.vendored.joml.Matrix4f;
import net.coderbot.iris.vendored.joml.Vector3f;
import net.minecraft.util.math.AxisAlignedBB;

/**
 * The shadow culling frustum for packs that declare {@code shadow.culling = reversed}.
 *
 * <p>Reversed culling is the answer to a problem the advanced frustum cannot solve on its own:
 * {@link AdvancedShadowCullingFrustum} only keeps casters that can reach the <em>camera</em>
 * frustum, which is what a pack wants when it samples the shadow map only for direct sun shadows.
 * A pack that also reads the shadow map for volumetric light, screen-space reflections or a voxel
 * volume needs casters that are outside the camera frustum too, and it tells us so by requesting
 * reversed culling.</p>
 *
 * <p>The shape is: everything within the outer {@code distanceCuller} (the pack's shadow distance)
 * is kept unless it is outside that distance; anything the voxel {@code boxCuller} says is close
 * enough stays unconditionally; the rest is decided by the extruded light-oriented planes of
 * {@link AdvancedShadowCullingFrustum}. This matches modern Oculus'
 * {@code ReversedAdvancedShadowCullingFrustum} one-for-one; only the camera plumbing differs
 * (1.12.2 has no {@code prepare()}, so the snap happens in {@code setPosition}).</p>
 */
public class ReversedAdvancedShadowCullingFrustum extends AdvancedShadowCullingFrustum {
    private final BoxCuller distanceCuller;

    public ReversedAdvancedShadowCullingFrustum(Matrix4f playerView, Matrix4f playerProjection,
                                                Vector3f shadowLightVectorFromOrigin, BoxCuller voxelCuller,
                                                BoxCuller distanceCuller) {
        super(playerView, playerProjection, shadowLightVectorFromOrigin, voxelCuller);

        this.distanceCuller = distanceCuller;
    }

    @Override
    public void setPosition(double cameraX, double cameraY, double cameraZ) {
        if (this.distanceCuller != null) {
            this.distanceCuller.setPosition(cameraX, cameraY, cameraZ);
        }

        super.setPosition(cameraX, cameraY, cameraZ);
    }

    @Override
    public boolean isBoundingBoxInFrustum(AxisAlignedBB aabb) {
        if (distanceCuller != null && distanceCuller.isCulled(aabb)) {
            return false;
        }

        // Anything inside the voxel distance must stay: the pack may read it from its voxel volume
        // even when it cannot cast into the camera frustum.
        if (boxCuller != null && !boxCuller.isCulled(aabb)) {
            return true;
        }

        return this.isVisible(aabb.minX, aabb.minY, aabb.minZ, aabb.maxX, aabb.maxY, aabb.maxZ);
    }

    // For Sodium. Relictium calls fastAabbTest() through FrustumExtended, and the shadow pass must
    // answer with the same three-stage test as isBoundingBoxInFrustum above.
    @Override
    public boolean fastAabbTest(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        if (distanceCuller != null && distanceCuller.isCulled(minX, minY, minZ, maxX, maxY, maxZ)) {
            return false;
        }

        if (boxCuller != null && !boxCuller.isCulled(minX, minY, minZ, maxX, maxY, maxZ)) {
            return true;
        }

        return this.isVisible(minX, minY, minZ, maxX, maxY, maxZ);
    }
}
