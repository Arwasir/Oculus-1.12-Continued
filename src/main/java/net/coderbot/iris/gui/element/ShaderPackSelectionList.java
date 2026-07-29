package net.coderbot.iris.gui.element;

import net.coderbot.iris.compat.sodium.wrapper.vertex.PoseStack;
import net.coderbot.iris.Iris;
import net.coderbot.iris.gui.GuiUtil;
import net.coderbot.iris.gui.screen.ShaderPackScreen;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.Style;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ObjectSelectionList;
import net.minecraft.util.text.*;

import java.util.Collection;
import java.util.function.Function;

public class ShaderPackSelectionList extends IrisObjectSelectionList<ShaderPackSelectionList.BaseEntry> {
    private static final ITextComponent PACK_LIST_LABEL = new TextComponentTranslation("pack.iris.list.label").setStyle(new Style().setColor(TextFormatting.GRAY).setItalic(true));

    private final ShaderPackScreen screen;
    private final TopButtonRowEntry topButtonRow;
    private ShaderPackEntry applied = null;

    public ShaderPackSelectionList(ShaderPackScreen screen, Minecraft client, int width, int height, int top, int bottom, int left, int right) {
        super(client, width, height, top, bottom, left, right, 20);

        this.screen = screen;
        this.topButtonRow = new TopButtonRowEntry(this, Iris.getIrisConfig().areShadersEnabled());

        refresh();
    }

    @Override
    public int getRowWidth() {
        return Math.min(308, width - 50);
    }

    public void refresh() {
        this.clearEntries();

        Collection<String> names;

        try {
            names = Iris.getShaderpacksDirectoryManager().enumerate();
        } catch (Throwable e) {
            Iris.logger.error("Error reading files while constructing selection UI", e);

            this.addLabelEntries(
                    new TextComponentString(""),
                    new TextComponentString("There was an error reading your shaderpacks directory")
                            .setStyle(new Style().setColor(TextFormatting.RED).setBold(true)),
                    new TextComponentString(""),
                    new TextComponentString("Check your logs for more information."),
                    new TextComponentString("Please file an issue report including a log file."),
                    new TextComponentString("If you are able to identify the file causing this, " +
                            "please include it in your report as well."),
                    new TextComponentString("Note that this might be an issue with folder " +
                            "permissions; ensure those are correct first.")
            );

            return;
        }

        this.addEntry(topButtonRow);

        topButtonRow.allowEnableShadersButton = names.size() > 0;

        int index = 0;

        for (String name : names) {
            index++;
            addPackEntry(index, name);
        }

        this.addLabelEntries(PACK_LIST_LABEL);
    }

    public void addPackEntry(int index, String name) {
        ShaderPackEntry entry = new ShaderPackEntry(index, this, name);

        Iris.getIrisConfig().getShaderPackName().ifPresent(currentPackName -> {
            if (name.equals(currentPackName)) {
                setSelected(entry);
                setApplied(entry);
            }
        });

        this.addEntry(entry);
    }

    public void addLabelEntries(ITextComponent... lines) {
        for (ITextComponent text : lines) {
            this.addEntry(new LabelEntry(text));
        }
    }

    public void select(String name) {
        for (int i = 0; i < getItemCount(); i++) {
            BaseEntry entry = getEntry(i);

            if (entry instanceof ShaderPackEntry && ((ShaderPackEntry) entry).packName.equals(name)) {
                setSelected(entry);

                return;
            }
        }
    }

    public ShaderPackEntry getApplied() {
        return this.applied;
    }

    public void setApplied(ShaderPackEntry entry) {
        this.applied = entry;
    }

    public TopButtonRowEntry getTopButtonRow() {
        return topButtonRow;
    }

    public static abstract class BaseEntry extends ObjectSelectionList.Entry<BaseEntry> {
        protected BaseEntry() {
        }
    }

    public static class ShaderPackEntry extends BaseEntry {
        private final String packName;
        private final ShaderPackSelectionList list;
        private final int index;

        public ShaderPackEntry(int index, ShaderPackSelectionList list, String packName) {
            this.packName = packName;
            this.list = list;
            this.index = index;
        }

        public boolean isApplied() {
            return list.getApplied() == this;
        }

        public boolean isSelected() {
            return list.getSelected() == this;
        }

        public String getPackName() {
            return packName;
        }

        @Override
        public void render(PoseStack poseStack, int index, int y, int x, int entryWidth, int entryHeight, int mouseX, int mouseY, boolean hovered, float tickDelta) {
            FontRenderer font = Minecraft.getMinecraft().fontRenderer;
            int color = 0xFFFFFF;
            String name = packName;

            boolean shadersEnabled = list.getTopButtonRow().shadersEnabled;

            if (font.getStringWidth(new TextComponentString(name).setStyle(new Style().setBold(true)).getFormattedText()) > this.list.getRowWidth() - 3) {
                name = font.trimStringToWidth(name, this.list.getRowWidth() - 8) + "...";
            }

            ITextComponent text = new TextComponentString(name);

            if (this.isMouseOver(mouseX, mouseY)) {
                text.getStyle().setBold(true);
            }

            if (shadersEnabled && this.isApplied()) {
                color = 0xFFF263;
            }

            if (!shadersEnabled && !this.isMouseOver(mouseX, mouseY)) {
                color = 0xA2A2A2;
            }

            font.drawString(text.getFormattedText(), (x + entryWidth / 2) - 2 - font.getStringWidth(text.getFormattedText()) / 2, y + (entryHeight - 11) / 2, color);
        }

        @Override
        public boolean mouseClicked(int mouseX, int mouseY, int button) {
            if (button != 0) {
                return false;
            }

            boolean didAnything = false;

            if (!list.getTopButtonRow().shadersEnabled) {
                list.getTopButtonRow().setShadersEnabled(true);
                didAnything = true;
            }

            if (!this.isSelected()) {
                this.list.select(this.index);
                didAnything = true;
            }

            return didAnything;
        }
    }

    public static class LabelEntry extends BaseEntry {
        private final ITextComponent label;

        public LabelEntry(ITextComponent label) {
            this.label = label;
        }

        @Override
        public void render(PoseStack poseStack, int index, int y, int x, int entryWidth, int entryHeight, int mouseX, int mouseY, boolean hovered, float tickDelta) {
            FontRenderer fr = Minecraft.getMinecraft().fontRenderer;
            fr.drawString(label.getFormattedText(), (x + entryWidth / 2) - 2 - fr.getStringWidth(label.getFormattedText()) / 2, y + (entryHeight - 11) / 2, 0xC2C2C2);
        }
    }

    public static class TopButtonRowEntry extends BaseEntry {
        private static final ITextComponent REFRESH_SHADER_PACKS_LABEL = new TextComponentTranslation("options.iris.refreshShaderPacks").setStyle(new Style().setColor(TextFormatting.AQUA));
        private static final ITextComponent NONE_PRESENT_LABEL = new TextComponentTranslation("options.iris.shaders.nonePresent").setStyle(new Style().setColor(TextFormatting.GRAY));
        private static final ITextComponent SHADERS_DISABLED_LABEL = new TextComponentTranslation("options.iris.shaders.disabled");
        private static final ITextComponent SHADERS_ENABLED_LABEL = new TextComponentTranslation("options.iris.shaders.enabled");
        private static final int REFRESH_BUTTON_WIDTH = 18;

        private final ShaderPackSelectionList list;
        private final IrisElementRow buttons = new IrisElementRow();
        private final EnableShadersButtonElement enableDisableButton;
        private final IrisElementRow.Element refreshPacksButton;

        public boolean allowEnableShadersButton = true;
        public boolean shadersEnabled;

        public TopButtonRowEntry(ShaderPackSelectionList list, boolean shadersEnabled) {
            this.list = list;
            this.shadersEnabled = shadersEnabled;
            this.enableDisableButton = new EnableShadersButtonElement(
                    getEnableDisableLabel(),
                    button -> {
                        if (this.allowEnableShadersButton) {
                            setShadersEnabled(!this.shadersEnabled);
                            GuiUtil.playButtonClickSound();
                            return true;
                        }

                        return false;
                    });
            this.refreshPacksButton = new IrisElementRow.IconButtonElement(
                    GuiUtil.Icon.REFRESH,
                    button -> {
                        this.list.refresh();

                        GuiUtil.playButtonClickSound();
                        return true;
                    });
            this.buttons.add(this.enableDisableButton, 0).add(this.refreshPacksButton, REFRESH_BUTTON_WIDTH);
        }

        public void setShadersEnabled(boolean shadersEnabled) {
            this.shadersEnabled = shadersEnabled;
            this.enableDisableButton.text = getEnableDisableLabel();
            this.list.screen.refreshScreenSwitchButton();
        }

        @Override
        public void render(PoseStack poseStack, int index, int y, int x, int entryWidth, int entryHeight, int mouseX, int mouseY, boolean hovered, float tickDelta) {
            this.buttons.setWidth(this.enableDisableButton, (entryWidth - 1) - REFRESH_BUTTON_WIDTH);
            this.enableDisableButton.centerX = x + (int) (entryWidth * 0.5);

            this.buttons.render(poseStack, x - 2, y - 3, 18, mouseX, mouseY, tickDelta, hovered);

            if (this.refreshPacksButton.isHovered()) {
                ShaderPackScreen.TOP_LAYER_RENDER_QUEUE.add(() ->
                        GuiUtil.drawTextPanel(Minecraft.getMinecraft().fontRenderer, poseStack, REFRESH_SHADER_PACKS_LABEL,
                                (mouseX - 8) - Minecraft.getMinecraft().fontRenderer.getStringWidth(REFRESH_SHADER_PACKS_LABEL.getFormattedText()), mouseY - 16));
            }
        }

        private ITextComponent getEnableDisableLabel() {
            return this.allowEnableShadersButton ? this.shadersEnabled ? SHADERS_ENABLED_LABEL : SHADERS_DISABLED_LABEL : NONE_PRESENT_LABEL;
        }

        @Override
        public boolean mouseClicked(int mouseX, int mouseY, int button) {
            return this.buttons.mouseClicked(mouseX, mouseY, button);
        }

        public static class EnableShadersButtonElement extends IrisElementRow.TextButtonElement {
            private int centerX;

            public EnableShadersButtonElement(ITextComponent text, Function<IrisElementRow.TextButtonElement, Boolean> onClick) {
                super(text, onClick);
            }

            @Override
            public void renderLabel(PoseStack poseStack, int x, int y, int width, int height, int mouseX, int mouseY, float tickDelta, boolean hovered) {
                int textX = this.centerX - (int) (this.font.getStringWidth(this.text.getFormattedText()) * 0.5);
                int textY = y + (int) ((height - 8) * 0.5);

                this.font.drawStringWithShadow(this.text.getFormattedText(), textX, textY, 0xFFFFFF);
            }
        }
    }
}
