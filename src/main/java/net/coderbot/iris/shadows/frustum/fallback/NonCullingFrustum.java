package net.coderbot.iris.shadows.frustum.fallback;

import net.minecraft.client.renderer.culling.ClippingHelper;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.math.AxisAlignedBB;

public class NonCullingFrustum extends Frustum {
    // See AdvancedShadowCullingFrustum: Frustum() re-inits the shared ClippingHelperImpl
    // singleton, which rewrites the already-built main frustum's planes. A zeroed helper also
    // makes the inherited isBoxInFrustum() return true, which is this class's stated contract.
    private static final ClippingHelper UNUSED_CLIPPING_HELPER = new ClippingHelper();

    public NonCullingFrustum() {
        super(UNUSED_CLIPPING_HELPER);
    }

    // for Sodium
    public boolean fastAabbTest(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        return true;
    }

    // For Immersive Portals
    // NB: The shadow culling in Immersive Portals must be disabled, because when Advanced Shadow Frustum Culling
    //     is not active, we are at a point where we can make no assumptions how the shader pack uses the shadow
    //     pass beyond what it already tells us. So we cannot use any extra fancy culling methods.
    public boolean canDetermineInvisible(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        return false;
    }

    @Override
    public boolean isBoundingBoxInFrustum(AxisAlignedBB aabb) {
        return true;
    }
}
