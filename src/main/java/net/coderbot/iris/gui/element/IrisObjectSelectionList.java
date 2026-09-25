package net.coderbot.iris.gui.element;

import net.coderbot.iris.compat.sodium.wrapper.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ObjectSelectionList;

public class IrisObjectSelectionList<E extends ObjectSelectionList.Entry<E>> extends ObjectSelectionList<E> {
    public IrisObjectSelectionList(Minecraft client, int width, int height, int top, int bottom, int left, int right, int itemHeight) {
        super(client, width, height, top, bottom, left, right, itemHeight);
    }

    @Override
    protected void drawBackground() {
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
