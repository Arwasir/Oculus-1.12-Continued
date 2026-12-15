package net.coderbot.iris.gui.screen;

import io.github.singlerr.TextComponentExtension;
import lombok.experimental.ExtensionMethod;
import net.coderbot.iris.Iris;
import net.coderbot.iris.compat.sodium.wrapper.vertex.PoseStack;
import net.coderbot.iris.gui.GuiUtil;
import net.coderbot.iris.gui.NavigationController;
import net.coderbot.iris.gui.element.ShaderPackOptionList;
import net.coderbot.iris.gui.element.ShaderPackSelectionList;
import net.coderbot.iris.gui.element.widget.AbstractElementWidget;
import net.coderbot.iris.gui.element.widget.CommentedElementWidget;
import net.coderbot.iris.shaderpack.ShaderPack;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.input.Keyboard;

import java.io.IOException;
import java.io.InputStream;
import java.awt.Desktop;
import java.net.URI;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

@ExtensionMethod({TextComponentExtension.class})
public class ShaderPackScreen extends GuiScreen implements HudHideable {
    /**
     * Queue rendering to happen on top of all elements. Useful for tooltips or dialogs.
     */
    public static final Set<Runnable> TOP_LAYER_RENDER_QUEUE = new HashSet<>();

    private static final ITextComponent SELECT_TITLE = new TextComponentTranslation("pack.iris.select.title").withStyle(TextFormatting.GRAY, TextFormatting.ITALIC);
    private static final ITextComponent CONFIGURE_TITLE = new TextComponentTranslation("pack.iris.configure.title").withStyle(TextFormatting.GRAY, TextFormatting.ITALIC);
    private static final int COMMENT_PANEL_WIDTH = 314;
    private static final String development = "Development Environment";
    private final GuiScreen parent;
    private final ITextComponent irisTextComponent;
    private final ITextComponent title;
    private ShaderPackSelectionList shaderPackList;
    private @Nullable ShaderPackOptionList shaderOptionList = null;
    private @Nullable NavigationController navigation = null;
    private GuiButton screenSwitchButton;
    private ITextComponent notificationDialog = null;
    private int notificationDialogTimer = 0;
    private @Nullable AbstractElementWidget<?> hoveredElement = null;
    private Optional<ITextComponent> hoveredElementCommentTitle = Optional.empty();
    private List<String> hoveredElementCommentBody = new ArrayList<>();
    private int hoveredElementCommentTimer = 0;
    private boolean optionMenuOpen = false;
    private boolean dropChanges = false;
    private ITextComponent developmentComponent;
    private ITextComponent updateComponent;
    private boolean guiHidden = false;
    private float guiButtonHoverTimer = 0.0f;

    private static final int BTN_DONE = 0;
    private static final int BTN_APPLY = 1;
    private static final int BTN_CANCEL = 2;
    private static final int BTN_OPEN_FOLDER = 3;
    private static final int BTN_SCREEN_SWITCH = 4;
    private static final int BTN_GUI_TOGGLE = 5;

    public ShaderPackScreen(GuiScreen parent) {
        super();
        this.title = new TextComponentTranslation("options.iris.shaderPackSelection.title");
        this.parent = parent;

        String irisName = Iris.MODNAME + " " + Iris.getVersion();

        if (irisName.contains("-development-environment")) {
            this.developmentComponent = new TextComponentString("Development Environment").withStyle(TextFormatting.GOLD);
            irisName = irisName.replace("-development-environment", "");
        }

        this.irisTextComponent = new TextComponentString(irisName).withStyle(TextFormatting.GRAY);

        refreshForChangedPack();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float delta) {
        if (!this.guiHidden) {
            // Translucent dark dim over the world (or over the cleared framebuffer when not in
            // a world), matching modern Oculus/Sodium. Never draw the dirt options background.
            this.drawGradientRect(0, 0, width, height, 0x4F232323, 0x4F232323);
        }

        PoseStack poseStack = new PoseStack();

        if (!this.guiHidden) {
            if (optionMenuOpen && this.shaderOptionList != null) {
                this.shaderOptionList.drawScreen(mouseX, mouseY, delta);
            } else {
                this.shaderPackList.drawScreen(mouseX, mouseY, delta);
            }
        }

        super.drawScreen(mouseX, mouseY, delta);

        if (!this.guiHidden) {
            drawCenteredString(this.fontRenderer, this.title.getFormattedText(), (int) (this.width * 0.5), 8, 0xFFFFFF);

            if (notificationDialog != null && notificationDialogTimer > 0) {
                drawCenteredString(this.fontRenderer, notificationDialog.getFormattedText(), (int) (this.width * 0.5), 21, 0xFFFFFF);
            } else {
                if (optionMenuOpen) {
                    drawCenteredString(this.fontRenderer, CONFIGURE_TITLE.getFormattedText(), (int) (this.width * 0.5), 21, 0xFFFFFF);
                } else {
                    drawCenteredString(this.fontRenderer, SELECT_TITLE.getFormattedText(), (int) (this.width * 0.5), 21, 0xFFFFFF);
                }
            }

            if (this.isDisplayingComment()) {
                int panelHeight = Math.max(50, 18 + (this.hoveredElementCommentBody.size() * 10));
                int x = (int) (0.5 * this.width) - 157;
                int y = this.height - (panelHeight + 4);
                GuiUtil.drawPanel(poseStack, x, y, COMMENT_PANEL_WIDTH, panelHeight);
                this.fontRenderer.drawStringWithShadow(this.hoveredElementCommentTitle.orElse(new TextComponentString("")).getFormattedText(), x + 4, y + 4, 0xFFFFFF);
                for (int i = 0; i < this.hoveredElementCommentBody.size(); i++) {
                    this.fontRenderer.drawStringWithShadow(this.hoveredElementCommentBody.get(i), x + 4, (y + 16) + (i * 10), 0xFFFFFF);
                }
            }
        }

        for (Runnable render : TOP_LAYER_RENDER_QUEUE) {
            render.run();
        }
        TOP_LAYER_RENDER_QUEUE.clear();

        if (this.developmentComponent != null) {
            this.fontRenderer.drawStringWithShadow(developmentComponent.getFormattedText(), 2, this.height - 10, 0xFFFFFF);
            this.fontRenderer.drawStringWithShadow(irisTextComponent.getFormattedText(), 2, this.height - 20, 0xFFFFFF);
        } else if (this.updateComponent != null) {
            this.fontRenderer.drawStringWithShadow(updateComponent.getFormattedText(), 2, this.height - 10, 0xFFFFFF);
            this.fontRenderer.drawStringWithShadow(irisTextComponent.getFormattedText(), 2, this.height - 20, 0xFFFFFF);
        } else {
            this.fontRenderer.drawStringWithShadow(irisTextComponent.getFormattedText(), 2, this.height - 10, 0xFFFFFF);
        }
    }

    @Override
    public void initGui() {
        super.initGui();
        int bottomCenter = this.width / 2 - 50;
        int topCenter = this.width / 2 - 76;
        boolean inWorld = this.mc.world != null;

        if (this.shaderOptionList != null) {
            this.shaderOptionList.cancelInteraction();
        }
        if (this.shaderPackList != null) {
            this.shaderPackList.cancelInteraction();
        }

        this.shaderPackList = new ShaderPackSelectionList(this, this.mc, this.width, this.height, 32, this.height - 58, 0, this.width);

        if (Iris.getCurrentPack().isPresent() && this.navigation != null) {
            ShaderPack currentPack = Iris.getCurrentPack().get();

            this.shaderOptionList = new ShaderPackOptionList(this, this.navigation, currentPack, this.mc, this.width, this.height, 32, this.height - 58, 0, this.width);
            this.navigation.setActiveOptionList(this.shaderOptionList);

            this.shaderOptionList.rebuild();
        } else {
            optionMenuOpen = false;
            this.shaderOptionList = null;
        }

        this.shaderPackList.setRenderBackground(false);
        if (shaderOptionList != null) {
            this.shaderOptionList.setRenderBackground(false);
        }

        this.buttonList.clear();

        if (!this.guiHidden) {
            this.buttonList.add(new GuiButton(BTN_DONE, bottomCenter + 104, this.height - 27, 100, 20, "Done"));
            this.buttonList.add(new GuiButton(BTN_APPLY, bottomCenter, this.height - 27, 100, 20,
                    new TextComponentTranslation("options.iris.apply").getFormattedText()));
            this.buttonList.add(new GuiButton(BTN_CANCEL, bottomCenter - 104, this.height - 27, 100, 20, "Cancel"));
            this.buttonList.add(new GuiButton(BTN_OPEN_FOLDER, topCenter - 78, this.height - 51, 152, 20,
                    new TextComponentTranslation("options.iris.openShaderPackFolder").getFormattedText()));
            this.screenSwitchButton = new GuiButton(BTN_SCREEN_SWITCH, topCenter + 78, this.height - 51, 152, 20, "");
            this.buttonList.add(this.screenSwitchButton);

            refreshScreenSwitchButton();
        }

        if (inWorld) {
            ITextComponent showOrHide = this.guiHidden
                    ? new TextComponentTranslation("options.iris.gui.show")
                    : new TextComponentTranslation("options.iris.gui.hide");

            this.buttonList.add(new GuiButton(BTN_GUI_TOGGLE, this.width - 40, this.height - 39, 20, 20,
                    this.guiHidden ? "S" : "H"));
        }

        this.hoveredElement = null;
        this.hoveredElementCommentTimer = 0;
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        switch (button.id) {
            case BTN_DONE:
                closeScreen();
                break;
            case BTN_APPLY:
                this.applyChanges();
                break;
            case BTN_CANCEL:
                this.dropChangesAndClose();
                break;
            case BTN_OPEN_FOLDER:
                openShaderPackFolder();
                break;
            case BTN_SCREEN_SWITCH:
                this.optionMenuOpen = !this.optionMenuOpen;
                this.applyChanges();
                this.initGui();
                break;
            case BTN_GUI_TOGGLE:
                this.guiHidden = !this.guiHidden;
                this.initGui();
                break;
        }
    }

    public void refreshForChangedPack() {
        if (Iris.getCurrentPack().isPresent()) {
            ShaderPack currentPack = Iris.getCurrentPack().get();

            this.navigation = new NavigationController(currentPack.getMenuContainer());

            if (this.shaderOptionList != null) {
                this.shaderOptionList.applyShaderPack(currentPack);
                this.shaderOptionList.rebuild();
            }
        } else {
            this.navigation = null;
        }

        refreshScreenSwitchButton();
    }

    public void refreshScreenSwitchButton() {
        if (this.screenSwitchButton != null) {
            this.screenSwitchButton.displayString =
                    optionMenuOpen ?
                            new TextComponentTranslation("options.iris.shaderPackList").getFormattedText()
                            : new TextComponentTranslation("options.iris.shaderPackSettings").getFormattedText();
            this.screenSwitchButton.enabled = optionMenuOpen || shaderPackList.getTopButtonRow().shadersEnabled;
        }
    }

    @Override
    protected void keyTyped(char typedChar, int key) throws IOException {
        if (key == Keyboard.KEY_ESCAPE) {
            if (this.guiHidden) {
                this.guiHidden = false;
                this.initGui();
            } else if (this.navigation != null && this.navigation.hasHistory()) {
                this.navigation.back();
            } else if (this.optionMenuOpen) {
                this.optionMenuOpen = false;
                this.initGui();
            }
        }

        super.keyTyped(typedChar, key);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        if (!this.guiHidden) {
            if (optionMenuOpen && this.shaderOptionList != null) {
                this.shaderOptionList.handleMouseInput();
            } else if (this.shaderPackList != null) {
                this.shaderPackList.handleMouseInput();
            }
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);

        // GuiScreen handles vanilla GuiButtons above. Forward the same click with fresh event
        // coordinates to the active list only when a button did not consume it (and the screen
        // was not replaced/rebuilt by that button action).
        if (this.mc.currentScreen == this && !this.guiHidden && this.selectedButton == null) {
            if (optionMenuOpen && this.shaderOptionList != null) {
                this.shaderOptionList.mouseClicked(mouseX, mouseY, mouseButton);
            } else if (this.shaderPackList != null) {
                this.shaderPackList.mouseClicked(mouseX, mouseY, mouseButton);
            }
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        super.mouseReleased(mouseX, mouseY, state);

        if (this.mc.currentScreen == this && !this.guiHidden) {
            if (optionMenuOpen && this.shaderOptionList != null) {
                this.shaderOptionList.mouseReleased(mouseX, mouseY, state);
            } else if (this.shaderPackList != null) {
                this.shaderPackList.mouseReleased(mouseX, mouseY, state);
            }
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);

        if (this.mc.currentScreen == this && !this.guiHidden) {
            if (optionMenuOpen && this.shaderOptionList != null) {
                this.shaderOptionList.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
            } else if (this.shaderPackList != null) {
                this.shaderPackList.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
            }
        }
    }

    public void onPackListFilesDrop(List<Path> paths) {
        List<Path> packs = paths.stream().filter(Iris::isValidShaderpack).collect(Collectors.toList());

        for (Path pack : packs) {
            String fileName = pack.getFileName().toString();

            try {
                Iris.getShaderpacksDirectoryManager().copyPackIntoDirectory(fileName, pack);
            } catch (FileAlreadyExistsException e) {
                this.notificationDialog = new TextComponentTranslation(
                        "options.iris.shaderPackSelection.copyErrorAlreadyExists",
                        fileName
                ).withStyle(TextFormatting.RED, TextFormatting.ITALIC);

                this.notificationDialogTimer = 100;
                this.shaderPackList.refresh();

                return;
            } catch (IOException e) {
                Iris.logger.warn("Error copying dragged shader pack", e);

                this.notificationDialog = new TextComponentTranslation(
                        "options.iris.shaderPackSelection.copyError",
                        fileName
                ).withStyle(TextFormatting.RED, TextFormatting.ITALIC);

                this.notificationDialogTimer = 100;
                this.shaderPackList.refresh();

                return;
            }
        }

        this.shaderPackList.refresh();

        if (packs.size() == 0) {
            if (paths.size() == 1) {
                String fileName = paths.get(0).getFileName().toString();

                this.notificationDialog = new TextComponentTranslation(
                        "options.iris.shaderPackSelection.failedAddSingle",
                        fileName
                ).withStyle(TextFormatting.RED, TextFormatting.ITALIC);
            } else {
                this.notificationDialog = new TextComponentTranslation(
                        "options.iris.shaderPackSelection.failedAdd"
                ).withStyle(TextFormatting.RED, TextFormatting.ITALIC);
            }

        } else if (packs.size() == 1) {
            String packName = packs.get(0).getFileName().toString();

            this.notificationDialog = new TextComponentTranslation(
                    "options.iris.shaderPackSelection.addedPack",
                    packName
            ).withStyle(TextFormatting.YELLOW, TextFormatting.ITALIC);

            this.shaderPackList.select(packName);
        } else {
            this.notificationDialog = new TextComponentTranslation(
                    "options.iris.shaderPackSelection.addedPacks",
                    packs.size()
            ).withStyle(TextFormatting.YELLOW, TextFormatting.ITALIC);
        }

        this.notificationDialogTimer = 100;
    }

    public void displayNotification(ITextComponent component) {
        this.notificationDialog = component;
        this.notificationDialogTimer = 100;
    }

    public void onOptionMenuFilesDrop(List<Path> paths) {
        if (paths.size() != 1) {
            this.notificationDialog = new TextComponentTranslation(
                    "options.iris.shaderPackGameSettings.tooManyFiles"
            ).withStyle(TextFormatting.RED, TextFormatting.ITALIC);
            this.notificationDialogTimer = 100;

            return;
        }

        this.importPackOptions(paths.get(0));
    }

    public void importPackOptions(Path settingFile) {
        try (InputStream in = Files.newInputStream(settingFile)) {
            Properties properties = new Properties();
            properties.load(in);

            Iris.queueShaderPackOptionsFromProperties(properties);

            this.notificationDialog = new TextComponentTranslation(
                    "options.iris.shaderPackGameSettings.importedSettings",
                    settingFile.getFileName().toString()
            ).withStyle(TextFormatting.YELLOW, TextFormatting.ITALIC);
            this.notificationDialogTimer = 100;

            if (this.navigation != null) {
                this.navigation.refresh();
            }
        } catch (Exception e) {
            Iris.logger.error("Error importing shader settings file \"" + settingFile.toString() + "\"", e);

            this.notificationDialog = new TextComponentTranslation(
                    "options.iris.shaderPackGameSettings.failedImport",
                    settingFile.getFileName().toString()
            ).withStyle(TextFormatting.RED, TextFormatting.ITALIC);
            this.notificationDialogTimer = 100;
        }
    }

    @Override
    public void onGuiClosed() {
        if (!dropChanges) {
            applyChanges();
        } else {
            discardChanges();
        }
    }

    public void closeScreen() {
        this.mc.displayGuiScreen(parent);
    }

    private void dropChangesAndClose() {
        dropChanges = true;
        closeScreen();
    }

    public void applyChanges() {
        ShaderPackSelectionList.BaseEntry base = this.shaderPackList.getSelected();

        if (!(base instanceof ShaderPackSelectionList.ShaderPackEntry)) {
            return;
        }

        ShaderPackSelectionList.ShaderPackEntry entry = (ShaderPackSelectionList.ShaderPackEntry) base;
        this.shaderPackList.setApplied(entry);

        String name = entry.getPackName();

        if (!name.equals(Iris.getCurrentPackName())) {
            Iris.clearShaderPackOptionQueue();
        }

        boolean enabled = this.shaderPackList.getTopButtonRow().shadersEnabled;

        String previousPackName = Iris.getIrisConfig().getShaderPackName().orElse(null);
        boolean previousShadersEnabled = Iris.getIrisConfig().areShadersEnabled();

        if (!name.equals(previousPackName) || enabled != previousShadersEnabled || !Iris.getShaderPackOptionQueue().isEmpty() || Iris.shouldResetShaderPackOptionsOnNextReload()) {
            Iris.getIrisConfig().setShaderPackName(name);
            IrisApi.getInstance().getConfig().setShadersEnabledAndApply(enabled);

            // A rejected pack disables shaders inside the reload and leaves the config at false.
            // Without this resync the toggle keeps its old value, and the next onGuiClosed sees
            // enabled != previousShadersEnabled and applies the same rejected pack again.
            this.shaderPackList.getTopButtonRow().shadersEnabled = Iris.getIrisConfig().areShadersEnabled();
        }

        refreshForChangedPack();
    }

    private void discardChanges() {
        Iris.clearShaderPackOptionQueue();
    }

    private void openShaderPackFolder() {
        CompletableFuture.runAsync(() -> {
            try {
                Desktop.getDesktop().browse(Iris.getShaderpacksDirectoryManager().getDirectoryUri());
            } catch (Exception e) {
                Iris.logger.error("Failed to open shader pack folder", e);
            }
        });
    }

    public void setElementHoveredStatus(AbstractElementWidget<?> widget, boolean hovered) {
        if (hovered && widget != this.hoveredElement) {
            this.hoveredElement = widget;

            if (widget instanceof CommentedElementWidget) {
                this.hoveredElementCommentTitle = ((CommentedElementWidget<?>) widget).getCommentTitle();

                Optional<ITextComponent> commentBody = ((CommentedElementWidget<?>) widget).getCommentBody();
                if (!commentBody.isPresent()) {
                    this.hoveredElementCommentBody.clear();
                } else {
                    String rawCommentBody = commentBody.get().getFormattedText();

                    if (rawCommentBody.endsWith(".")) {
                        rawCommentBody = rawCommentBody.substring(0, rawCommentBody.length() - 1);
                    }
                    List<String> splitByPeriods = Arrays.stream(rawCommentBody.split("\\. [ ]*")).collect(Collectors.toList());
                    this.hoveredElementCommentBody = new ArrayList<>();
                    for (String text : splitByPeriods) {
                        this.hoveredElementCommentBody.addAll(this.fontRenderer.listFormattedStringToWidth(text, COMMENT_PANEL_WIDTH - 8));
                    }
                }
            } else {
                this.hoveredElementCommentTitle = Optional.empty();
                this.hoveredElementCommentBody.clear();
            }

            this.hoveredElementCommentTimer = 0;
        } else if (!hovered && widget == this.hoveredElement) {
            this.hoveredElement = null;
            this.hoveredElementCommentTitle = Optional.empty();
            this.hoveredElementCommentBody.clear();
            this.hoveredElementCommentTimer = 0;
        }
    }

    public boolean isDisplayingComment() {
        return this.hoveredElementCommentTimer > 20 &&
                this.hoveredElementCommentTitle.isPresent() &&
                !this.hoveredElementCommentBody.isEmpty();
    }
}
