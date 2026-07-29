package net.coderbot.iris.pipeline;

import net.coderbot.iris.compat.sodium.wrapper.vertex.PoseStack;
import net.coderbot.batchedentityrendering.impl.FullyBufferedMultiBufferSource;
import net.coderbot.iris.mixin.GameRendererAccessor;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.util.EnumHand;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.Item;
import net.minecraft.world.GameType;

public class HandRenderer {
    public static final HandRenderer INSTANCE = new HandRenderer();
    public static final float DEPTH = 0.125F;
    private final FullyBufferedMultiBufferSource bufferSource = new FullyBufferedMultiBufferSource();
    private boolean ACTIVE;
    private boolean renderingSolid;

    private void setupGlState(EntityRenderer entityRenderer, float tickDelta) {
        ((GameRendererAccessor) entityRenderer).invokeSetupCameraTransform(tickDelta, 0);
    }

    private boolean canRender() {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.player;
        if (player == null) return false;
        return !mc.gameSettings.hideGUI
                && !player.isPlayerSleeping()
                && mc.playerController.getCurrentGameType() != GameType.SPECTATOR;
    }

    public boolean isHandTranslucent(EnumHand hand) {
        Item item = Minecraft.getMinecraft().player.getItemStackFromSlot(hand == EnumHand.OFF_HAND ? EntityEquipmentSlot.OFFHAND : EntityEquipmentSlot.MAINHAND).getItem();

        if (item instanceof ItemBlock) {
            return false;
        }

        return false;
    }

    public boolean isAnyHandTranslucent() {
        return isHandTranslucent(EnumHand.MAIN_HAND) || isHandTranslucent(EnumHand.OFF_HAND);
    }

    public void renderSolid(PoseStack poseStack, float tickDelta, ActiveRenderInfo camera, EntityRenderer entityRenderer, WorldRenderingPipeline pipeline) {
        if (!canRender() || !IrisApi.getInstance().isShaderPackInUse()) {
            return;
        }

        ACTIVE = true;

        pipeline.setPhase(WorldRenderingPhase.HAND_SOLID);

        poseStack.pushPose();

        Minecraft.getMinecraft().profiler.startSection("iris_hand");

        setupGlState(entityRenderer, tickDelta);

        renderingSolid = true;

        Minecraft.getMinecraft().profiler.endSection();

        poseStack.popPose();

        bufferSource.endBatch();

        renderingSolid = false;

        pipeline.setPhase(WorldRenderingPhase.NONE);

        ACTIVE = false;
    }

    public void renderTranslucent(PoseStack poseStack, float tickDelta, ActiveRenderInfo camera, EntityRenderer entityRenderer, WorldRenderingPipeline pipeline) {
        if (!canRender() || !isAnyHandTranslucent() || !IrisApi.getInstance().isShaderPackInUse()) {
            return;
        }

        ACTIVE = true;

        pipeline.setPhase(WorldRenderingPhase.HAND_TRANSLUCENT);

        poseStack.pushPose();

        Minecraft.getMinecraft().profiler.startSection("iris_hand_translucent");

        setupGlState(entityRenderer, tickDelta);

        poseStack.popPose();

        Minecraft.getMinecraft().profiler.endSection();

        bufferSource.endBatch();

        pipeline.setPhase(WorldRenderingPhase.NONE);

        ACTIVE = false;
    }

    public boolean isActive() {
        return ACTIVE;
    }

    public boolean isRenderingSolid() {
        return renderingSolid;
    }

    public FullyBufferedMultiBufferSource getBufferSource() {
        return bufferSource;
    }
}
