package net.coderbot.iris.gui.option;

import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.util.text.ITextComponent;

import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

public class ShadowDistanceOption extends ProgressOption {

    public ShadowDistanceOption(String string, double d, double e, float f, Function<GameSettings, Double> function, BiConsumer<GameSettings, Double> biConsumer, BiFunction<GameSettings, ProgressOption, ITextComponent> biFunction) {
        super(string, d, e, f, function, biConsumer, biFunction);
    }

    @Override
    public GuiButton createButton(GameSettings options, int x, int y, int width) {
        GuiButton widget = new ShadowDistanceSliderButton(options, x, y, width, 20, this);

        widget.enabled = IrisVideoSettings.isShadowDistanceSliderEnabled();

        return widget;
    }
}
