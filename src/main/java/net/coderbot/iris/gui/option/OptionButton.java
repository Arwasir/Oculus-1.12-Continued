package net.coderbot.iris.gui.option;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.util.text.ITextComponent;

import java.util.function.Consumer;

public class OptionButton extends GuiButton {
    private final Option option;

    public OptionButton(int x, int y, int width, int height, Option option, ITextComponent message, Consumer<GuiButton> onClick) {
        super(0, x, y, width, height, message.getFormattedText());
        this.option = option;
    }

    public Option getOption() {
        return option;
    }
}
