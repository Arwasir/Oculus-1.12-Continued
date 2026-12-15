package net.coderbot.iris.gui.element;

import net.coderbot.iris.compat.sodium.wrapper.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ObjectSelectionList;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.input.Mouse;

public class IrisObjectSelectionList<E extends ObjectSelectionList.Entry<E>> extends ObjectSelectionList<E> {
    private E pressedEntry;
    private boolean scrollbarDragging;
    private int scrollbarDragY;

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
    public void clearEntries() {
        super.clearEntries();
        this.pressedEntry = null;
        this.scrollbarDragging = false;
    }

    /**
     * 1.12.2's GuiSlot only reports list clicks through the stale mouseX/mouseY fields captured
     * during the previous draw, and calls elementClicked twice on a press. The screen forwards
     * real mouse events here with fresh coordinates instead; this method only handles wheel and
     * scrollbar dragging.
     */
    @Override
    public void handleMouseInput() {
        int eventX = Mouse.getEventX() * this.width / this.mc.displayWidth;
        int eventY = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
        int eventButton = Mouse.getEventButton();
        boolean buttonState = Mouse.getEventButtonState();

        if (this.isMouseOverList(eventX, eventY)) {
            int wheel = Mouse.getEventDWheel();

            if (wheel != 0) {
                int direction = wheel > 0 ? -1 : 1;
                this.amountScrolled += (float) (direction * this.slotHeight / 2);
                this.bindAmountScrolled();
            }
        }

        if (buttonState && eventButton == 0) {
            if (this.isScrollbarHovered(eventX, eventY) && this.getMaxScroll() > 0) {
                this.beginScrollbarDrag(eventY);
            }
        } else if (eventButton == 0 && !buttonState) {
            this.scrollbarDragging = false;
        } else if (this.scrollbarDragging && Mouse.isButtonDown(0)) {
            this.amountScrolled -= (float) (eventY - this.scrollbarDragY) * this.scrollMultiplier;
            this.scrollbarDragY = eventY;
            this.bindAmountScrolled();
        }
    }

    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (!this.visible || this.isScrollbarHovered(mouseX, mouseY)) {
            return false;
        }

        int index = this.getEntryIndexAt(mouseX, mouseY);

        if (index < 0) {
            this.pressedEntry = null;
            return false;
        }

        E entry = this.getEntry(index);

        if (entry == null) {
            this.pressedEntry = null;
            return false;
        }

        if (button == 0) {
            this.pressedEntry = entry;
        }

        this.selectedElement = index;

        return entry.mouseClicked(mouseX, mouseY, button);
    }

    public boolean mouseReleased(int mouseX, int mouseY, int button) {
        E entry = this.pressedEntry;
        this.pressedEntry = null;

        if (entry != null) {
            return entry.mouseReleased(mouseX, mouseY, button);
        }

        return false;
    }

    public boolean mouseClickMove(int mouseX, int mouseY, int button, long timeSinceLastClick) {
        E entry = this.pressedEntry;

        if (entry instanceof ShaderPackOptionList.ElementRowEntry) {
            ((ShaderPackOptionList.ElementRowEntry) entry).mouseDragged(mouseX, mouseY, button);
            return true;
        }

        return false;
    }

    public void cancelInteraction() {
        E entry = this.pressedEntry;
        this.pressedEntry = null;
        this.scrollbarDragging = false;

        if (entry instanceof ShaderPackOptionList.ElementRowEntry) {
            ((ShaderPackOptionList.ElementRowEntry) entry).cancelInteraction();
        }
    }

    private boolean isMouseOverList(int mouseX, int mouseY) {
        return mouseY >= this.top && mouseY <= this.bottom
                && mouseX >= this.left && mouseX <= this.right;
    }

    private boolean isScrollbarHovered(int mouseX, int mouseY) {
        int scrollBarX = this.getScrollBarX();
        return mouseY >= this.top && mouseY <= this.bottom
                && mouseX >= scrollBarX && mouseX <= scrollBarX + 6;
    }

    private void beginScrollbarDrag(int mouseY) {
        this.scrollbarDragging = true;
        this.scrollbarDragY = mouseY;
        this.scrollMultiplier = -1.0F;

        int maxScroll = Math.max(1, this.getMaxScroll());
        int thumbHeight = (int) ((float) (this.bottom - this.top) * (this.bottom - this.top) / (float) this.getContentHeight());
        thumbHeight = MathHelper.clamp(thumbHeight, 32, this.bottom - this.top - 8);
        int trackHeight = this.bottom - this.top - thumbHeight;

        if (trackHeight > 0) {
            this.scrollMultiplier /= (float) trackHeight / (float) maxScroll;
        }
    }

    private int getEntryIndexAt(int mouseX, int mouseY) {
        if (!this.isMouseOverList(mouseX, mouseY)) {
            return -1;
        }

        int rowLeft = this.left + this.width / 2 - this.getListWidth() / 2;
        int rowRight = this.left + this.width / 2 + this.getListWidth() / 2;

        if (mouseX < rowLeft || mouseX > rowRight) {
            return -1;
        }

        int relativeY = mouseY - this.top - this.headerPadding + (int) this.amountScrolled - 4;

        if (relativeY < 0) {
            return -1;
        }

        int index = relativeY / this.slotHeight;

        if (index < 0 || index >= this.getItemCount()) {
            return -1;
        }

        return index;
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
