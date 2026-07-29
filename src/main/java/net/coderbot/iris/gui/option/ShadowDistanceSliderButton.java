package net.coderbot.iris.gui.option;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;

public class ShadowDistanceSliderButton extends SliderButton {
    public ShadowDistanceSliderButton(GameSettings gameOptions, int x, int y, int width, int height, ProgressOption option) {
        super(gameOptions, x, y, width, height, option);
    }

    public boolean isMouseOver(double mouseX, double mouseY) {
        boolean actuallyActive = this.enabled;
        this.enabled = true;

        // Temporarily set active to true so that isMouseOver doesn't immediately bail out.
        boolean mouseOver = super.mousePressed(Minecraft.getMinecraft(), (int) mouseX, (int) mouseY);

        this.enabled = actuallyActive;
        return mouseOver;
    }
}
