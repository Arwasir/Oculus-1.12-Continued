package net.coderbot.iris.shadows.frustum;

import net.minecraft.client.renderer.culling.ClippingHelper;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.math.AxisAlignedBB;

public class CullEverythingFrustum extends Frustum {
    // See AdvancedShadowCullingFrustum: Frustum() re-inits the shared ClippingHelperImpl
    // singleton, which rewrites the already-built main frustum's planes. The methods this class
    // relies on are overridden; Sodium queries fastAabbTest(), vanilla entities use
    // isBoundingBoxInFrustum().
    private static final ClippingHelper UNUSED_CLIPPING_HELPER = new ClippingHelper();

    public CullEverythingFrustum() {
        super(UNUSED_CLIPPING_HELPER);
    }

    // for Sodium
    public boolean fastAabbTest(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        return false;
    }

    // For Immersive Portals
    // We return false here since isVisible is going to return false anyways.
    public boolean canDetermineInvisible(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        return false;
    }

    @Override
    public boolean isBoundingBoxInFrustum(AxisAlignedBB aabb) {
        return false;
    }
}
