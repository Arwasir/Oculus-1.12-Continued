package net.minecraft.client.renderer;

import net.coderbot.iris.compat.sodium.wrapper.vertex.PoseStack;
import net.coderbot.iris.compat.sodium.wrapper.math.Matrix4f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import it.unimi.dsi.fastutil.objects.ObjectList;

public class LevelRenderer {
    private WorldClient level;
    private RenderBuffers renderBuffers;
    private int frameId;
    private boolean generateClouds;

    public RenderManager getEntityRenderDispatcher() {
        return null;
    }

    public ObjectList<RenderChunkInfo> getRenderChunks() {
        return null;
    }

    public void renderChunkLayer(RenderType terrainLayer, PoseStack modelView, double cameraX, double cameraY, double cameraZ) {
    }

    public void setupRender(ActiveRenderInfo camera, net.minecraft.client.renderer.culling.Frustum frustum, boolean hasForcedFrustum, int frame, boolean spectator) {
    }

    public void renderEntity(Entity entity, double cameraX, double cameraY, double cameraZ, float tickDelta, PoseStack poseStack, MultiBufferSource bufferSource) {
    }

    public void renderLevel(PoseStack poseStack, float partialTicks, long nanoTime, boolean renderBlockOutline, ActiveRenderInfo camera, EntityRenderer gameRenderer, LightTexture lightTexture, Matrix4f projectionMatrix) {
    }

    public WorldClient getLevel() {
        return this.level;
    }

    public int getFrameId() {
        return this.frameId;
    }

    public void setFrameId(int frame) {
        this.frameId = frame;
    }

    public RenderBuffers getRenderBuffers() {
        return this.renderBuffers;
    }

    public void setRenderBuffers(RenderBuffers buffers) {
        this.renderBuffers = buffers;
    }

    public boolean shouldRegenerateClouds() {
        return this.generateClouds;
    }

    public void setShouldRegenerateClouds(boolean shouldRegenerate) {
        this.generateClouds = shouldRegenerate;
    }

    public static class RenderChunkInfo {
    }
}
