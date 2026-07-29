package net.coderbot.iris.gui.option;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.util.text.ITextComponent;

public abstract class Option {
    private final String translationKey;

    public Option(String translationKey) {
        this.translationKey = translationKey;
    }

    public String getTranslationKey() {
        return translationKey;
    }

    public abstract GuiButton createButton(GameSettings options, int x, int y, int width);
}
