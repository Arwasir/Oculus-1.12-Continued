package net.coderbot.iris.gui.option;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.settings.GameSettings;

public class SliderButton extends GuiButton {
    protected final ProgressOption option;
    protected final GameSettings gameSettings;

    public SliderButton(GameSettings gameOptions, int x, int y, int width, int height, ProgressOption option) {
        super(0, x, y, width, height, "");
        this.gameSettings = gameOptions;
        this.option = option;
    }

    public ProgressOption getOption() {
        return option;
    }
}
