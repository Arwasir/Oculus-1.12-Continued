package net.coderbot.iris.shadows.frustum.fallback;

import net.coderbot.iris.shadows.frustum.BoxCuller;
import net.minecraft.client.renderer.culling.ClippingHelper;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.math.AxisAlignedBB;

public class BoxCullingFrustum extends Frustum {
    // See AdvancedShadowCullingFrustum: Frustum() re-inits the shared ClippingHelperImpl
    // singleton, which rewrites the already-built main frustum's planes. This class overrides
    // every method the culler uses, so it gets a private, never-initialised helper.
    private static final ClippingHelper UNUSED_CLIPPING_HELPER = new ClippingHelper();

    private final BoxCuller boxCuller;

    public BoxCullingFrustum(BoxCuller boxCuller) {
        super(UNUSED_CLIPPING_HELPER);

        this.boxCuller = boxCuller;
    }

    @Override
    public void setPosition(double cameraX, double cameraY, double cameraZ) {
        boxCuller.setPosition(cameraX, cameraY, cameraZ);
    }

    // for Sodium
    // TODO: Better way to do this... Maybe we shouldn't be using a frustum for the box culling in the first place!
    public boolean fastAabbTest(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        return !boxCuller.isCulled(minX, minY, minZ, maxX, maxY, maxZ);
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
        return !boxCuller.isCulled(aabb);
    }
}
