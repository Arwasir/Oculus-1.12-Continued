package net.minecraft.client.gui;

import net.coderbot.iris.compat.sodium.wrapper.vertex.PoseStack;

public class GuiComponent extends Gui {
    private static final Gui GUI = new Gui();

    public static void blit(PoseStack poseStack, int x, int y, int u, int v, int width, int height, int textureWidth, int textureHeight) {
        innerBlit(x, x + width, y, y + height, 0, width, height, u, v, textureWidth, textureHeight);
    }

    private static void innerBlit(int x1, int x2, int y1, int y2, int blitOffset, float uWidth, float vHeight, float u, float v, int textureWidth, int textureHeight) {
        Gui.drawModalRectWithCustomSizedTexture(x1, y1, u, v, x2 - x1, y2 - y1, textureWidth, textureHeight);
    }

    public static void fill(PoseStack poseStack, int x1, int y1, int x2, int y2, int color) {
        Gui.drawRect(x1, y1, x2, y2, color);
    }

    public static void hLine(PoseStack poseStack, int x1, int x2, int y, int color) {
        GUI.drawHorizontalLine(x1, x2, y, color);
    }

    public static void vLine(PoseStack poseStack, int x, int y1, int y2, int color) {
        GUI.drawVerticalLine(x, y1, y2, color);
    }
}
