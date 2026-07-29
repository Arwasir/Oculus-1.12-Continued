package net.minecraft.client.gui;

import net.coderbot.iris.compat.sodium.wrapper.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import java.util.ArrayList;
import java.util.List;

public abstract class ObjectSelectionList<E extends ObjectSelectionList.Entry<E>> extends GuiSlot {
    private final List<E> entries = new ArrayList<>();
    private E selected;
    protected int x0;
    protected int x1;

    public ObjectSelectionList(Minecraft client, int width, int height, int top, int bottom, int itemHeight) {
        super(client, width, height, top, bottom, itemHeight);
        this.left = 0;
        this.right = width;
        this.x0 = this.left;
        this.x1 = this.right;
    }

    public ObjectSelectionList(Minecraft client, int width, int height, int top, int bottom, int left, int right, int itemHeight) {
        super(client, width, height, top, bottom, itemHeight);
        this.left = left;
        this.right = right;
        this.x0 = left;
        this.x1 = right;
    }

    public int getRowWidth() {
        return this.width - 8;
    }

    public void addEntry(E entry) {
        this.entries.add(entry);
    }

    public void clearEntries() {
        this.entries.clear();
    }

    public E getEntry(int index) {
        if (index >= 0 && index < entries.size()) {
            return entries.get(index);
        }
        return null;
    }

    public int getItemCount() {
        return this.entries.size();
    }

    public void setSelected(E entry) {
        this.selected = entry;
    }

    public E getSelected() {
        return this.selected;
    }

    public void setScrollAmount(double amount) {
        this.amountScrolled = (float) amount;
    }

    public double getScrollAmount() {
        return this.amountScrolled;
    }

    public void setRenderBackground(boolean drawBackground) {
        // Stub for 1.16+ API
    }

    protected int getScrollbarPosition() {
        return this.width - 6;
    }

    protected int getHorizontalPosition() {
        return getScrollbarPosition();
    }

    @Override
    protected int getSize() {
        return this.entries.size();
    }

    protected E getListEntry(int index) {
        return this.entries.get(index);
    }

    @Override
    protected void drawSlot(int slotIndex, int xPos, int yPos, int slotHeight, int mouseX, int mouseY, float partialTicks) {
        E entry = this.entries.get(slotIndex);
        if (entry != null) {
            PoseStack poseStack = new PoseStack();
            int entryWidth = this.getRowWidth();
            boolean hovered = mouseX >= xPos && mouseX <= xPos + entryWidth && mouseY >= yPos && mouseY <= yPos + slotHeight;
            entry.render(poseStack, slotIndex, yPos, xPos, entryWidth, slotHeight, mouseX, mouseY, hovered, partialTicks);
        }
    }

    @Override
    protected void elementClicked(int slotIndex, boolean doubleClick, int mouseX, int mouseY) {
        E entry = this.entries.get(slotIndex);
        if (entry != null) {
            entry.mouseClicked(mouseX, mouseY, 0);
        }
    }

    public static abstract class Entry<T extends Entry<T>> {
        public abstract void render(PoseStack poseStack, int index, int y, int x, int entryWidth, int entryHeight, int mouseX, int mouseY, boolean hovered, float tickDelta);

        public boolean mouseClicked(int mouseX, int mouseY, int button) {
            return false;
        }

        public boolean mouseReleased(int mouseX, int mouseY, int button) {
            return false;
        }

        public boolean isMouseOver(int mouseX, int mouseY) {
            return false;
        }
    }
}
