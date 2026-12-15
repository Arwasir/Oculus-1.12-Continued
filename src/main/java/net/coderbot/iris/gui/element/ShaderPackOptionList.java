package net.coderbot.iris.gui.element;

import net.coderbot.iris.Iris;
import net.coderbot.iris.gui.FileDialogUtil;
import net.coderbot.iris.gui.GuiUtil;
import net.coderbot.iris.gui.NavigationController;
import net.coderbot.iris.gui.element.widget.AbstractElementWidget;
import net.coderbot.iris.gui.element.widget.OptionMenuConstructor;
import net.coderbot.iris.gui.screen.ShaderPackScreen;
import net.coderbot.iris.shaderpack.ShaderPack;
import net.coderbot.iris.shaderpack.option.menu.OptionMenuContainer;
import net.coderbot.iris.compat.sodium.wrapper.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ObjectSelectionList;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.Style;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

public class ShaderPackOptionList extends IrisObjectSelectionList<ShaderPackOptionList.BaseEntry> {
    private final List<AbstractElementWidget<?>> elementWidgets = new ArrayList<>();
    private final ShaderPackScreen screen;
    private final NavigationController navigation;
    private OptionMenuContainer container;

    public ShaderPackOptionList(ShaderPackScreen screen, NavigationController navigation, ShaderPack pack, Minecraft client, int width, int height, int top, int bottom, int left, int right) {
        super(client, width, height, top, bottom, left, right, 24);
        this.navigation = navigation;
        this.screen = screen;

        applyShaderPack(pack);
    }

    public void applyShaderPack(ShaderPack pack) {
        this.container = pack.getMenuContainer();
    }

    public void rebuild() {
        for (AbstractElementWidget<?> widget : this.elementWidgets) {
            widget.resetInteractionState();
        }
        this.elementWidgets.clear();
        this.clearEntries();
        this.setScrollAmount(0);
        OptionMenuConstructor.constructAndApplyToScreen(this.container, this.screen, this, navigation);
    }

    public void refresh() {
        this.elementWidgets.forEach(widget -> widget.init(this.screen, this.navigation));
    }

    @Override
    public int getRowWidth() {
        return Math.min(400, width - 12);
    }

    public void addHeader(ITextComponent text, boolean backButton) {
        this.addEntry(new HeaderEntry(this.screen, this.navigation, text, backButton));
    }

    public void addWidgets(int columns, List<AbstractElementWidget<?>> elements) {
        this.elementWidgets.addAll(elements);

        List<AbstractElementWidget<?>> row = new ArrayList<>();
        for (AbstractElementWidget<?> element : elements) {
            row.add(element);

            if (row.size() >= columns) {
                this.addEntry(new ElementRowEntry(screen, this.navigation, row));
                row = new ArrayList<>();
            }
        }

        if (row.size() > 0) {
            while (row.size() < columns) {
                row.add(AbstractElementWidget.EMPTY);
            }

            this.addEntry(new ElementRowEntry(screen, this.navigation, row));
        }
    }

    public NavigationController getNavigation() {
        return navigation;
    }

    public abstract static class BaseEntry extends ObjectSelectionList.Entry<BaseEntry> {
        protected final NavigationController navigation;

        protected BaseEntry(NavigationController navigation) {
            this.navigation = navigation;
        }
    }

    public static class HeaderEntry extends BaseEntry {
        public static final ITextComponent BACK_BUTTON_TEXT = new TextComponentString("< ").appendSibling(new TextComponentTranslation("options.iris.back").setStyle(new Style().setItalic(true)));
        public static final ITextComponent RESET_BUTTON_TEXT_INACTIVE = new TextComponentTranslation("options.iris.reset").setStyle(new Style().setColor(TextFormatting.GRAY));
        public static final ITextComponent RESET_BUTTON_TEXT_ACTIVE = new TextComponentTranslation("options.iris.reset").setStyle(new Style().setColor(TextFormatting.YELLOW));

        public static final ITextComponent RESET_HOLD_SHIFT_TOOLTIP = new TextComponentTranslation("options.iris.reset.tooltip.holdShift").setStyle(new Style().setColor(TextFormatting.GOLD));
        public static final ITextComponent RESET_TOOLTIP = new TextComponentTranslation("options.iris.reset.tooltip").setStyle(new Style().setColor(TextFormatting.RED));
        public static final ITextComponent IMPORT_TOOLTIP = new TextComponentTranslation("options.iris.importSettings.tooltip")
                .setStyle(new Style().setColor(TextFormatting.AQUA));
        public static final ITextComponent EXPORT_TOOLTIP = new TextComponentTranslation("options.iris.exportSettings.tooltip")
                .setStyle(new Style().setColor(TextFormatting.GOLD));

        private static final int MIN_SIDE_BUTTON_WIDTH = 42;
        private static final int BUTTON_HEIGHT = 16;

        private final ShaderPackScreen screen;
        private final @Nullable IrisElementRow backButton;
        private final IrisElementRow utilityButtons = new IrisElementRow();
        private final IrisElementRow.TextButtonElement resetButton;
        private final IrisElementRow.IconButtonElement importButton;
        private final IrisElementRow.IconButtonElement exportButton;
        private final ITextComponent text;

        public HeaderEntry(ShaderPackScreen screen, NavigationController navigation, ITextComponent text, boolean hasBackButton) {
            super(navigation);

            if (hasBackButton) {
                this.backButton = new IrisElementRow().add(
                        new IrisElementRow.TextButtonElement(BACK_BUTTON_TEXT, this::backButtonClicked),
                        Math.max(MIN_SIDE_BUTTON_WIDTH, Minecraft.getMinecraft().fontRenderer.getStringWidth(BACK_BUTTON_TEXT.getFormattedText()) + 8)
                );
            } else {
                this.backButton = null;
            }

            this.resetButton = new IrisElementRow.TextButtonElement(
                    RESET_BUTTON_TEXT_INACTIVE, this::resetButtonClicked);
            this.importButton = new IrisElementRow.IconButtonElement(
                    GuiUtil.Icon.IMPORT, GuiUtil.Icon.IMPORT_COLORED, this::importSettingsButtonClicked);
            this.exportButton = new IrisElementRow.IconButtonElement(
                    GuiUtil.Icon.EXPORT, GuiUtil.Icon.EXPORT_COLORED, this::exportSettingsButtonClicked);

            this.utilityButtons
                    .add(this.importButton, 15)
                    .add(this.exportButton, 15)
                    .add(this.resetButton, Math.max(MIN_SIDE_BUTTON_WIDTH, Minecraft.getMinecraft().fontRenderer.getStringWidth(RESET_BUTTON_TEXT_INACTIVE.getFormattedText()) + 8));

            this.screen = screen;
            this.text = text;
        }

        @Override
        public void render(PoseStack poseStack, int index, int y, int x, int entryWidth, int entryHeight, int mouseX, int mouseY, boolean hovered, float tickDelta) {
            // Draw dividing line
            Gui.drawRect(x - 3, (y + entryHeight) - 2, x + entryWidth, (y + entryHeight) - 1, 0x66BEBEBE);

            FontRenderer font = Minecraft.getMinecraft().fontRenderer;

            // Draw header text
            new Gui().drawCenteredString(font, text.getFormattedText(), x + (int) (entryWidth * 0.5), y + 5, 0xFFFFFF);

            GuiUtil.bindIrisWidgetsTexture();

            // Draw back button if present
            if (this.backButton != null) {
                backButton.render(poseStack, x, y, BUTTON_HEIGHT, mouseX, mouseY, tickDelta, hovered);
            }

            boolean shiftDown = GuiScreen.isShiftKeyDown();

            // Set the appearance of the reset button
            this.resetButton.disabled = !shiftDown;
            this.resetButton.text = shiftDown ? RESET_BUTTON_TEXT_ACTIVE : RESET_BUTTON_TEXT_INACTIVE;

            // Draw the utility buttons
            this.utilityButtons.renderRightAligned(poseStack, (x + entryWidth) - 3, y, BUTTON_HEIGHT, mouseX, mouseY, tickDelta, hovered);

            // Draw the reset button's tooltip
            if (this.resetButton.isHovered()) {
                ITextComponent tooltip = shiftDown ? RESET_TOOLTIP : RESET_HOLD_SHIFT_TOOLTIP;
                queueBottomRightAnchoredTooltip(poseStack, mouseX, mouseY, font, tooltip);
            }
            // Draw the import/export button tooltips
            if (this.importButton.isHovered()) {
                queueBottomRightAnchoredTooltip(poseStack, mouseX, mouseY, font, IMPORT_TOOLTIP);
            }
            if (this.exportButton.isHovered()) {
                queueBottomRightAnchoredTooltip(poseStack, mouseX, mouseY, font, EXPORT_TOOLTIP);
            }
        }

        private void queueBottomRightAnchoredTooltip(PoseStack poseStack, int x, int y, FontRenderer font, ITextComponent text) {
            ShaderPackScreen.TOP_LAYER_RENDER_QUEUE.add(() -> GuiUtil.drawTextPanel(
                    font, poseStack, text,
                    x - (font.getStringWidth(text.getFormattedText()) + 10), y - 16
            ));
        }

        @Override
        public boolean mouseClicked(int mouseX, int mouseY, int button) {
            boolean backButtonResult = backButton != null && backButton.mouseClicked(mouseX, mouseY, button);
            boolean utilButtonResult = utilityButtons.mouseClicked(mouseX, mouseY, button);

            return backButtonResult || utilButtonResult;
        }

        private boolean backButtonClicked(IrisElementRow.TextButtonElement button) {
            this.navigation.back();
            GuiUtil.playButtonClickSound();

            return true;
        }

        private boolean resetButtonClicked(IrisElementRow.TextButtonElement button) {
            if (GuiScreen.isShiftKeyDown()) {
                Iris.resetShaderPackOptionsOnNextReload();
                this.screen.applyChanges();
                GuiUtil.playButtonClickSound();

                return true;
            }

            return false;
        }

        private boolean importSettingsButtonClicked(IrisElementRow.IconButtonElement button) {
            GuiUtil.playButtonClickSound();

            // Invalid state to be in
            if (!Iris.getCurrentPack().isPresent()) {
                return false;
            }

            // Displaying a dialog when the game is full-screened can cause severe issues
            if (Minecraft.getMinecraft().isFullScreen()) {
                this.screen.displayNotification(
                        new TextComponentTranslation("options.iris.mustDisableFullscreen")
                                .setStyle(new Style().setColor(TextFormatting.RED).setBold(true)));
                return false;
            }

            final ShaderPackScreen originalScreen = this.screen;

            FileDialogUtil.fileSelectDialog(
                            FileDialogUtil.DialogType.OPEN, "Import Shader Settings from File",
                            Iris.getShaderpacksDirectory().resolve(Iris.getCurrentPackName() + ".txt"),
                            "Shader Pack Settings (.txt)", "*.txt")
                    .whenComplete((path, err) -> {
                        if (err != null) {
                            Iris.logger.error("Error selecting shader settings from file", err);

                            return;
                        }

                        if (Minecraft.getMinecraft().currentScreen == originalScreen) {
                            path.ifPresent(originalScreen::importPackOptions);
                        }
                    });

            return true;
        }

        private boolean exportSettingsButtonClicked(IrisElementRow.IconButtonElement button) {
            GuiUtil.playButtonClickSound();

            // Invalid state to be in
            if (!Iris.getCurrentPack().isPresent()) {
                return false;
            }

            // Displaying a dialog when the game is full-screened can cause severe issues
            if (Minecraft.getMinecraft().isFullScreen()) {
                this.screen.displayNotification(
                        new TextComponentTranslation("options.iris.mustDisableFullscreen")
                                .setStyle(new Style().setColor(TextFormatting.RED).setBold(true)));
                return false;
            }

            FileDialogUtil.fileSelectDialog(
                            FileDialogUtil.DialogType.SAVE, "Export Shader Settings to File",
                            Iris.getShaderpacksDirectory().resolve(Iris.getCurrentPackName() + ".txt"),
                            "Shader Pack Settings (.txt)", "*.txt")
                    .whenComplete((path, err) -> {
                        if (err != null) {
                            Iris.logger.error("Error selecting file to export shader settings", err);

                            return;
                        }

                        path.ifPresent(p -> {
                            Properties toSave = new Properties();

                            Path sourceTxtPath = Iris.getShaderpacksDirectory().resolve(Iris.getCurrentPackName() + ".txt");
                            if (Files.exists(sourceTxtPath)) {
                                try (InputStream in = Files.newInputStream(sourceTxtPath)) {
                                    toSave.load(in);
                                } catch (IOException ignored) {
                                }
                            }

                            try (OutputStream out = Files.newOutputStream(p)) {
                                toSave.store(out, null);
                            } catch (IOException e) {
                                Iris.logger.error("Error saving properties to \"" + p + "\"", e);
                            }
                        });
                    });

            return true;
        }
    }

    public static class ElementRowEntry extends BaseEntry {
        private final List<AbstractElementWidget<?>> widgets;
        private final ShaderPackScreen screen;

        private int cachedWidth;
        private int cachedPosX;
        private int pressedWidget = -1;

        public ElementRowEntry(ShaderPackScreen screen, NavigationController navigation, List<AbstractElementWidget<?>> widgets) {
            super(navigation);

            this.screen = screen;
            this.widgets = widgets;
        }

        @Override
        public void render(PoseStack poseStack, int index, int y, int x, int entryWidth, int entryHeight, int mouseX, int mouseY, boolean hovered, float tickDelta) {
            this.cachedWidth = entryWidth;
            this.cachedPosX = x;

            int totalWidthWithoutMargins = entryWidth - (2 * (widgets.size() - 1));

            totalWidthWithoutMargins -= 3;

            float singleWidgetWidth = (float) totalWidthWithoutMargins / widgets.size();

            for (int i = 0; i < widgets.size(); i++) {
                AbstractElementWidget<?> widget = widgets.get(i);
                boolean widgetHovered = hovered && (getHoveredWidget(mouseX) == i);
                widget.render(poseStack, x + (int) ((singleWidgetWidth + 2) * i), y, (int) singleWidgetWidth, entryHeight + 2, mouseX, mouseY, tickDelta, widgetHovered);

                screen.setElementHoveredStatus(widget, widgetHovered);
            }
        }

        public int getHoveredWidget(int mouseX) {
            if (cachedWidth <= 0 || widgets.isEmpty()) {
                return 0;
            }

            float positionAcrossWidget = ((float) MathHelper.clamp(mouseX - cachedPosX, 0, cachedWidth)) / cachedWidth;

            return MathHelper.clamp((int) Math.floor(widgets.size() * positionAcrossWidget), 0, widgets.size() - 1);
        }

        @Override
        public boolean mouseClicked(int mouseX, int mouseY, int button) {
            int widgetIndex = getHoveredWidget(mouseX);
            this.pressedWidget = widgetIndex;

            return this.widgets.get(widgetIndex).mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public boolean mouseReleased(int mouseX, int mouseY, int button) {
            int widgetIndex = this.pressedWidget;
            this.pressedWidget = -1;

            if (widgetIndex < 0 || widgetIndex >= widgets.size()) {
                widgetIndex = getHoveredWidget(mouseX);
            }

            return this.widgets.get(widgetIndex).mouseReleased(mouseX, mouseY, button);
        }

        public void mouseDragged(int mouseX, int mouseY, int button) {
            if (this.pressedWidget >= 0 && this.pressedWidget < widgets.size()) {
                this.widgets.get(this.pressedWidget).mouseDragged(mouseX, mouseY);
            }
        }

        public void cancelInteraction() {
            if (this.pressedWidget >= 0 && this.pressedWidget < widgets.size()) {
                this.widgets.get(this.pressedWidget).resetInteractionState();
            }
            this.pressedWidget = -1;
        }
    }
}
