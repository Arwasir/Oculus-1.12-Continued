package net.coderbot.iris.gui.screen;

import net.coderbot.iris.Iris;
import net.coderbot.iris.config.IrisConfig;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * In-game settings screen for Oculus, opened from Forge Mod List -&gt; oculus -&gt; Config.
 *
 * <p>Edits the live {@link IrisConfig} ({@code config/oculus.properties}).
 * "Apply &amp; Reload" saves and calls {@link Iris#reload()} immediately, so no
 * R key, no restart and no rebuild is needed. "Done" saves and returns.</p>
 *
 * <p>Conventions mirror {@link ShaderPackScreen}: MCP names, {@code buttonList},
 * {@code actionPerformed(GuiButton)}, {@code mc.displayGuiScreen}.</p>
 */
public class OculusConfigGui extends GuiScreen {
    private static final int BTN_SHADERS = 0;
    private static final int BTN_DEBUG_VIEW = 1;
    private static final int BTN_PACKS = 2;
    private static final int BTN_APPLY_RELOAD = 3;
    private static final int BTN_DONE = 4;

    private static final String[] DEBUG_VIEWS = new String[] { "off", "normals", "solid" };

    private final GuiScreen parent;
    private String status = "";

    public OculusConfigGui(GuiScreen parent) {
        this.parent = parent;
    }

    private IrisConfig config() {
        return Iris.getIrisConfig();
    }

    @Override
    public void initGui() {
        this.buttonList.clear();
        int centerX = this.width / 2;
        int y = this.height / 4;

        IrisConfig config = config();
        boolean available = config != null;

        GuiButton shadersButton = new GuiButton(BTN_SHADERS, centerX - 155, y, 150, 20,
                "Shaders: " + (available && config.areShadersEnabled() ? "ON" : "OFF"));
        shadersButton.enabled = available;
        this.buttonList.add(shadersButton);

        GuiButton debugButton = new GuiButton(BTN_DEBUG_VIEW, centerX + 5, y, 150, 20,
                "Terrain Debug: " + (available ? config.getDebugTerrainView() : "?"));
        debugButton.enabled = available;
        this.buttonList.add(debugButton);
        y += 24;

        GuiButton packsButton = new GuiButton(BTN_PACKS, centerX - 155, y, 310, 20, "Shader Packs...");
        packsButton.enabled = available;
        this.buttonList.add(packsButton);
        y += 24;

        GuiButton applyButton = new GuiButton(BTN_APPLY_RELOAD, centerX - 155, y, 310, 20, "Apply & Reload Shaders");
        applyButton.enabled = available;
        this.buttonList.add(applyButton);
        y += 24;

        this.buttonList.add(new GuiButton(BTN_DONE, centerX - 100, this.height - 28, 200, 20, "Done"));

        if (!available) {
            this.status = "Config unavailable (Iris not initialized yet).";
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        IrisConfig config = config();

        if (button.id == BTN_DONE) {
            saveQuietly(config);
            this.mc.displayGuiScreen(this.parent);
            return;
        }

        if (config == null) {
            return;
        }

        if (button.id == BTN_SHADERS) {
            config.setShadersEnabled(!config.areShadersEnabled());
            button.displayString = "Shaders: " + (config.areShadersEnabled() ? "ON" : "OFF");
            saveQuietly(config);
        } else if (button.id == BTN_DEBUG_VIEW) {
            config.setDebugTerrainView(nextDebugView(config.getDebugTerrainView()));
            button.displayString = "Terrain Debug: " + config.getDebugTerrainView();
            saveQuietly(config);
        } else if (button.id == BTN_PACKS) {
            saveQuietly(config);
            this.mc.displayGuiScreen(new ShaderPackScreen(this));
        } else if (button.id == BTN_APPLY_RELOAD) {
            saveQuietly(config);
            try {
                Iris.reload();
                this.status = "Reloaded at " + new SimpleDateFormat("HH:mm:ss").format(new Date())
                        + ". Terrain Debug: " + config.getDebugTerrainView();
                // Program set may have changed; refresh labels from the re-read config.
                initGui();
            } catch (IOException e) {
                Iris.logger.error("Config GUI reload failed", e);
                this.status = "Reload FAILED, see latest.log.";
            }
        }
    }

    private static String nextDebugView(String current) {
        for (int i = 0; i < DEBUG_VIEWS.length; i++) {
            if (DEBUG_VIEWS[i].equalsIgnoreCase(current)) {
                return DEBUG_VIEWS[(i + 1) % DEBUG_VIEWS.length];
            }
        }
        return DEBUG_VIEWS[0];
    }

    private void saveQuietly(IrisConfig config) {
        if (config == null) {
            return;
        }
        try {
            config.save();
        } catch (IOException e) {
            Iris.logger.error("Config GUI save failed", e);
            this.status = "Save FAILED, see latest.log.";
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        this.drawGradientRect(0, 0, this.width, this.height, 0x4F232323, 0x4F232323);
        this.drawCenteredString(this.fontRenderer, "Oculus Settings", this.width / 2, 20, 0xFFFFFF);
        this.drawCenteredString(this.fontRenderer,
                "Terrain Debug 'normals' paints raw vertex normals as color (R also reloads).",
                this.width / 2, 34, 0xA0A0A0);
        if (!this.status.isEmpty()) {
            this.drawCenteredString(this.fontRenderer, this.status, this.width / 2, this.height - 42, 0xFFFFA0);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
