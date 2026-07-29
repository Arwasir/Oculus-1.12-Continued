package net.coderbot.iris.gui.option;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.util.text.ITextComponent;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

public class ProgressOption extends Option {
    private final double min;
    private final double max;
    private final float step;
    private final Function<GameSettings, Double> getter;
    private final BiConsumer<GameSettings, Double> setter;
    private final BiFunction<GameSettings, ProgressOption, ITextComponent> tooltipFunction;
    private List<String> tooltip;

    public ProgressOption(String translationKey, double min, double max, float step,
                          Function<GameSettings, Double> getter,
                          BiConsumer<GameSettings, Double> setter,
                          BiFunction<GameSettings, ProgressOption, ITextComponent> tooltipFunction) {
        super(translationKey);
        this.min = min;
        this.max = max;
        this.step = step;
        this.getter = getter;
        this.setter = setter;
        this.tooltipFunction = tooltipFunction;
    }

    public double get(GameSettings options) {
        return getter.apply(options);
    }

    public void set(GameSettings options, double value) {
        setter.accept(options, value);
    }

    public double getMin() {
        return min;
    }

    public double getMax() {
        return max;
    }

    public float getStep() {
        return step;
    }

    public void setTooltip(List<String> tooltip) {
        this.tooltip = tooltip;
    }

    public List<String> getTooltip() {
        return tooltip;
    }

    public ITextComponent getFormattedLabel(GameSettings options) {
        if (tooltipFunction != null) {
            return tooltipFunction.apply(options, this);
        }
        return new net.minecraft.util.text.TextComponentString(getTranslationKey());
    }

    @Override
    public GuiButton createButton(GameSettings options, int x, int y, int width) {
        return new OptionButton(x, y, width, 20, this, getFormattedLabel(options), button -> {});
    }
}
