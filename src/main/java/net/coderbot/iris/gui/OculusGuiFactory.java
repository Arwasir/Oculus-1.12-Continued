package net.coderbot.iris.gui;

import net.coderbot.iris.gui.screen.OculusConfigGui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.fml.client.IModGuiFactory;

import java.util.Set;

/**
 * Forge config-GUI entry point for Oculus.
 *
 * <p>Wired via {@code guiFactory} on the {@code @Mod} annotation in
 * {@link net.coderbot.iris.Iris}. Makes Forge's Mod List show a "Config"
 * button that opens {@link OculusConfigGui}. All settings edit
 * {@code config/oculus.properties} through {@code IrisConfig} - the same file
 * the R-reload path reads, so GUI and file workflows never diverge.</p>
 */
public class OculusGuiFactory implements IModGuiFactory {
    @Override
    public void initialize(Minecraft minecraftInstance) {
        // No per-instance state needed.
    }

    @Override
    public boolean hasConfigGui() {
        return true;
    }

    @Override
    public GuiScreen createConfigGui(GuiScreen parentScreen) {
        return new OculusConfigGui(parentScreen);
    }

    @Override
    public Set<RuntimeOptionCategoryElement> runtimeGuiCategories() {
        return null;
    }
}
