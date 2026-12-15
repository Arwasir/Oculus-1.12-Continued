package net.coderbot.iris.gui.element;

import net.coderbot.iris.compat.sodium.wrapper.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ObjectSelectionList;
import net.minecraft.client.renderer.Tessellator;

public class IrisObjectSelectionList<E extends ObjectSelectionList.Entry<E>> extends ObjectSelectionList<E> {
    public IrisObjectSelectionList(Minecraft client, int width, int height, int top, int bottom, int left, int right, int itemHeight) {
        super(client, width, height, top, bottom, left, right, itemHeight);
    }

    @Override
    protected void drawBackground() {
        // The parent screen draws one translucent dim layer over the world. The list itself
        // must stay transparent like Sodium/modern Iris.
    }

    @Override
    protected void drawContainerBackground(Tessellator tessellator) {
        // Forge's GuiSlot draws the dirt options_background texture here by default.
        // Suppress it so no opaque dirt backdrop is drawn over the world or the parent screen.
    }

    @Override
    protected void overlayBackground(int startY, int endY, int startAlpha, int endAlpha) {
        // Vanilla GuiSlot uses the dirt texture for the top/bottom fade bars; replace them
        // with translucent dark strips instead.
        int alpha = Math.max(startAlpha, endAlpha);
        int stripAlpha = Math.min(255, Math.max(0, alpha)) * 0x66 / 255;
        Gui.drawRect(this.left, startY, this.left + this.width, endY, stripAlpha << 24);
    }

    @Override
    protected boolean isSelected(int index) {
        return this.getEntry(index) == this.getSelected();
    }

    @Override
    protected int getScrollbarPosition() {
        // Position the scrollbar at the rightmost edge of the screen.
        // By default, the scrollbar is positioned moderately offset from the center.
        return width - 6;
    }

    protected int getScrollBarX() {
        return this.width - 6;
    }

    @Override
    public int getListWidth() {
        return getRowWidth();
    }

    public void select(int entry) {
        setSelected(this.getEntry(entry));
    }
}
