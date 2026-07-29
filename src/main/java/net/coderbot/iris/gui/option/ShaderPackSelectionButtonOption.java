package net.coderbot.iris.gui.option;

import net.coderbot.iris.gui.screen.ShaderPackScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.text.TextComponentTranslation;

public class ShaderPackSelectionButtonOption extends Option {
    private final GuiScreen parent;
    private final Minecraft client;

    public ShaderPackSelectionButtonOption(GuiScreen parent, Minecraft client) {
        super("options.iris.shaderPackSelection");
        this.parent = parent;
        this.client = client;
    }

    @Override
    public GuiButton createButton(net.minecraft.client.settings.GameSettings options, int x, int y, int width) {
        return new OptionButton(
                x, y, width, 20,
                this,
                new TextComponentTranslation("options.iris.shaderPackSelection"),
                button -> client.displayGuiScreen(new ShaderPackScreen(parent))
        );
    }
}
