package net.coderbot.iris.gui.element.widget;

import net.coderbot.iris.compat.sodium.wrapper.vertex.PoseStack;
import net.coderbot.iris.gui.GuiUtil;
import net.coderbot.iris.gui.NavigationController;
import net.coderbot.iris.gui.screen.ShaderPackScreen;
import net.coderbot.iris.shaderpack.option.menu.OptionMenuStringOptionElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.input.Mouse;

public class SliderElementWidget extends StringElementWidget {
    private static final int PREVIEW_SLIDER_WIDTH = 4;
    private static final int ACTIVE_SLIDER_WIDTH = 6;

    private boolean mouseDown = false;
    private int lastX;
    private int lastWidth;

    public SliderElementWidget(OptionMenuStringOptionElement element) {
        super(element);
    }

    @Override
    public void init(ShaderPackScreen screen, NavigationController navigation) {
        super.init(screen, navigation);
        this.mouseDown = false;
    }

    @Override
    public void render(PoseStack poseStack, int x, int y, int width, int height, int mouseX, int mouseY, float tickDelta, boolean hovered) {
        this.lastX = x;
        this.lastWidth = width;
        this.updateRenderParams(width, 35);

        if (!hovered) {
            this.renderOptionWithValue(poseStack, x, y, width, height, false, (float) valueIndex / (valueCount - 1), PREVIEW_SLIDER_WIDTH);
        } else {
            this.renderSlider(poseStack, x, y, width, height, mouseX, mouseY, tickDelta);
        }

        if (GuiScreen.isShiftKeyDown()) {
            renderTooltip(poseStack, SET_TO_DEFAULT, mouseX, mouseY, hovered);
        } else if (!this.screen.isDisplayingComment()) {
            renderTooltip(poseStack, this.unmodifiedLabel, mouseX, mouseY, hovered);
        }

        if (this.mouseDown) {
            // Release if the mouse went off the slider or the button is no longer held
            if (!hovered || !Mouse.isButtonDown(0)) {
                this.onReleased();
                return;
            }

            whileDragging(x, width, mouseX);
        }
    }

    @Override
    public void resetInteractionState() {
        this.mouseDown = false;
    }

    @Override
    public void mouseDragged(int mouseX, int mouseY) {
        if (this.mouseDown && this.lastWidth > 0) {
            whileDragging(this.lastX, this.lastWidth, mouseX);
        }
    }

    private void renderSlider(PoseStack poseStack, int x, int y, int width, int height, int mouseX, int mouseY, float tickDelta) {
        GuiUtil.bindIrisWidgetsTexture();

        // Draw background button
        GuiUtil.drawButton(poseStack, x, y, width, height, false, false);
        // Draw slider area
        GuiUtil.drawButton(poseStack, x + 2, y + 2, width - 4, height - 4, false, true);

        // Range of x values the slider can occupy
        int sliderSpace = (width - 8) - ACTIVE_SLIDER_WIDTH;
        // Position of slider
        int sliderPos = (x + 4) + (int) (((float) valueIndex / (valueCount - 1)) * sliderSpace);
        // Draw slider
        GuiUtil.drawButton(poseStack, sliderPos, y + 4, ACTIVE_SLIDER_WIDTH, height - 8, this.mouseDown, false);

        // Draw value label
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        font.drawStringWithShadow(this.valueLabel.getFormattedText(), (int) (x + (width * 0.5)) - (int) (font.getStringWidth(this.valueLabel.getFormattedText()) * 0.5), y + 7, 0xFFFFFF);
    }

    private void whileDragging(int x, int width, int mouseX) {
        float mousePositionAcrossWidget = MathHelper.clamp((float) (mouseX - (x + 4)) / (width - 8), 0, 1);

        int newValueIndex = Math.min(valueCount - 1, (int) (mousePositionAcrossWidget * valueCount));

        if (valueIndex != newValueIndex) {
            this.valueIndex = newValueIndex;

            this.updateLabels();
        }
    }

    private void onReleased() {
        mouseDown = false;

        this.queue();
        this.navigation.refresh();

        GuiUtil.playButtonClickSound();
    }

    @Override
    public boolean mouseClicked(int mx, int my, int button) {
        if (button == 0) {
            if (GuiScreen.isShiftKeyDown()) {
                if (this.applyOriginalValue()) {
                    this.navigation.refresh();
                }
                GuiUtil.playButtonClickSound();

                return true;
            }

            mouseDown = true;
            GuiUtil.playButtonClickSound();

            return true;
        }

        // Do not use base widget's button click behavior
        return false;
    }

    @Override
    public boolean mouseReleased(int mx, int my, int button) {
        if (button == 0) {
            if (this.mouseDown) {
                this.onReleased();
                return true;
            }
            return false;
        }
        return super.mouseReleased(mx, my, button);
    }
}
