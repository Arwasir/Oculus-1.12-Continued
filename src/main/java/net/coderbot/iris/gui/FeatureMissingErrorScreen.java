package net.coderbot.iris.gui;

import net.coderbot.iris.compat.sodium.wrapper.vertex.PoseStack;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;

import java.util.ArrayList;
import java.util.List;

public class FeatureMissingErrorScreen extends GuiScreen {
    private final GuiScreen parent;
    private final ITextComponent titleComponent;
    private final ITextComponent messageComponent;
    private List<String> messageLines;

    public FeatureMissingErrorScreen(GuiScreen parent, ITextComponent title, ITextComponent message) {
        this.parent = parent;
        this.titleComponent = title;
        this.messageComponent = message;
        this.messageLines = new ArrayList<>();
    }

    @Override
    public void initGui() {
        super.initGui();
        FontRenderer font = this.fontRenderer;
        if (font != null) {
            this.messageLines = font.listFormattedStringToWidth(messageComponent.getFormattedText(), this.width - 50);
        }
        this.buttonList.add(new GuiButton(0, this.width / 2 - 100, 140, 200, 20, "Back"));
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            this.mc.displayGuiScreen(parent);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float delta) {
        this.drawGradientRect(0, 0, this.width, this.height, 0x4F232323, 0x4F232323);
        FontRenderer font = this.fontRenderer;
        if (font != null) {
            drawCenteredString(font, this.titleComponent.getFormattedText(), this.width / 2, 90, 0xFFFFFF);

            int y = 110;
            for (String line : this.messageLines) {
                drawCenteredString(font, line, this.width / 2, y, 0xFFFFFF);
                y += 10;
            }
        }
        super.drawScreen(mouseX, mouseY, delta);
    }
}
