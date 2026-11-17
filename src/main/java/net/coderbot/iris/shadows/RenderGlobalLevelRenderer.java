package net.coderbot.iris.shadows;

import net.coderbot.iris.compat.sodium.wrapper.vertex.PoseStack;
import net.coderbot.iris.mixin.LevelRendererAccessor;
import net.coderbot.iris.pipeline.PassMatrices;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.util.BlockRenderLayer;

/**
 * 1.12.2 port: {@link net.coderbot.iris.pipeline.ShadowRenderer} is written against the
 * 1.16.5 {@code LevelRenderer} API. 1.12.2 has no equivalent object — terrain is drawn by
 * {@code RenderGlobal} (routed to sodium by Relictium) and entities by {@code RenderManager} —
 * so this adapter forwards the shadow pass onto those 1.12.2 entry points.
 *
 * <p>Chunk layers go through {@code RenderGlobal.renderBlockLayer}, which Relictium overwrites
 * (MixinWorldRenderer:89) to derive its camera-relative chunk offsets from the interpolated
 * position of the entity argument — the same convention the main pass uses when it passes
 * {@code mc.getRenderViewEntity()}. Entity and block-entity draws go through
 * {@code RenderManager.renderEntityStatic}; their model-view comes from the GL matrix stack,
 * which {@code ShadowRenderer.setupGlState} loads with the shadow model-view for the whole
 * pass (1.12.2 has no per-draw MatrixStack to carry it, unlike 1.16.5).</p>
 *
 * <p>Not a {@link CullingDataCache}: Relictium replaces {@code RenderGlobal.setupTerrain}
 * entirely (MixinWorldRenderer:120) with a {@code SodiumWorldRenderer.updateChunks} call and
 * never touches the vanilla {@code renderInfos} / {@code displayListEntitiesDirty} traversal
 * state, so the shadow pass has no main-pass culling data to disturb. If that overwrite ever
 * disappears, this adapter must implement {@link CullingDataCache} and forward to the
 * {@code MixinLevelRenderer} implementation on {@code RenderGlobal} instead.</p>
 */
public class RenderGlobalLevelRenderer extends LevelRenderer {
    private final RenderGlobal renderGlobal;
    private Entity cameraEntity;
    private float partialTicks;

    public RenderGlobalLevelRenderer(RenderGlobal renderGlobal) {
        this.renderGlobal = renderGlobal;
    }

    public RenderGlobal getRenderGlobal() {
        return this.renderGlobal;
    }

    /**
     * Set once per frame before the pass runs (MixinLevelRenderer#iris$renderTerrainShadows).
     * Normally {@code mc.getRenderViewEntity()} and the frame's partial ticks.
     */
    public void setCamera(Entity cameraEntity, float partialTicks) {
        this.cameraEntity = cameraEntity;
        this.partialTicks = partialTicks;
    }

    @Override
    public RenderManager getEntityRenderDispatcher() {
        return ((LevelRendererAccessor) this.renderGlobal).getEntityRenderDispatcher();
    }

    @Override
    public WorldClient getLevel() {
        return ((LevelRendererAccessor) this.renderGlobal).getLevel();
    }

    @Override
    public void setupRender(ActiveRenderInfo camera, Frustum frustum, boolean hasForcedFrustum, int frame, boolean spectator) {
        // hasForcedFrustum is a 1.16.5 concept and is intentionally ignored: Relictium's
        // setupTerrain override computes its own (frame == renderDistanceChunks, MixinWorldRenderer:124)
        // and hands it to SodiumWorldRenderer.updateChunks.
        // camera is unused: the shadow frustum already carries the camera position
        // (ShadowRenderer centres it explicitly before this call).
        this.renderGlobal.setupTerrain(this.cameraEntity, this.partialTicks, frustum, frame, spectator);
    }

    @Override
    public void renderChunkLayer(RenderType terrainLayer, PoseStack modelView, double cameraX, double cameraY, double cameraZ) {
        // The camera coordinates are not forwarded: Relictium's renderBlockLayer override computes
        // its own from the entity argument, exactly as the vanilla main-pass call does.
        //
        // The pass's own model-view is published for its chunk draws instead of the chunk program
        // inferring it from "shadows are being rendered". This is the contract modern Iris
        // implements by handing the pose stack to
        // IrisChunkShaderInterface#setModelViewMatrix(Matrix4fc); the 1.12.2 chunk draw reaches
        // Sodium through a vanilla method with no matrix parameter, so the value travels through
        // PassMatrices for the duration of the draw and is cleared afterwards. The chunk program
        // therefore never needs to know which pass it is drawing.
        PassMatrices.setModelView(((Matrix4fAccess) (Object) modelView.last().pose()).copyIntoArray());

        try {
            this.renderGlobal.renderBlockLayer(toBlockRenderLayer(terrainLayer), this.partialTicks, 0, this.cameraEntity);
        } finally {
            PassMatrices.clear();
        }
    }

    @Override
    public void renderEntity(Entity entity, double cameraX, double cameraY, double cameraZ, float tickDelta,
                             PoseStack poseStack, MultiBufferSource bufferSource) {
        // renderEntityStatic translates by (interpolated entity position - renderManager.renderPos*)
        // and draws through the GL matrix stack; MixinLevelRenderer refreshes renderPos* to this
        // frame's camera before the pass starts (vanilla only refreshes it in
        // RenderGlobal.renderEntities, which runs after the shadow pass).
        this.getEntityRenderDispatcher().renderEntityStatic(entity, tickDelta, false);
    }

    private static BlockRenderLayer toBlockRenderLayer(RenderType terrainLayer) {
        if (terrainLayer == RenderType.solid()) {
            return BlockRenderLayer.SOLID;
        } else if (terrainLayer == RenderType.cutout()) {
            return BlockRenderLayer.CUTOUT;
        } else if (terrainLayer == RenderType.cutoutMipped()) {
            return BlockRenderLayer.CUTOUT_MIPPED;
        } else if (terrainLayer == RenderType.translucent()) {
            return BlockRenderLayer.TRANSLUCENT;
        }

        // ShadowRenderer only ever passes the four layers above; an unknown type means the
        // port's callers changed and this mapping needs revisiting.
        throw new IllegalArgumentException("Unknown RenderType for the shadow pass: " + terrainLayer);
    }
}
