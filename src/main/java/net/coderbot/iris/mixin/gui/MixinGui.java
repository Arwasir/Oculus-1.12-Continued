package net.coderbot.iris.mixin.gui;

import net.minecraft.client.renderer.GlStateManager;
import net.coderbot.iris.compat.sodium.wrapper.vertex.PoseStack;
import net.coderbot.iris.Iris;
import net.coderbot.iris.gui.screen.HudHideable;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(Gui.class)
public class MixinGui {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    public void iris$handleHudHidingScreens(PoseStack poseStack, float tickDelta, CallbackInfo ci) {
        net.coderbot.iris.Probe.log("IrisGUI", "gui render HEAD, fbo=" + org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_FRAMEBUFFER_BINDING));
        GuiScreen screen = this.minecraft.currentScreen;

        if (screen instanceof HudHideable) {
            ci.cancel();
        }
    }

    // TODO: Move this to a more appropriate mixin
    @Inject(method = "render", at = @At("RETURN"))
    public void iris$displayBigSodiumWarning(PoseStack poseStack, float tickDelta, CallbackInfo ci) {
        if (Iris.isSodiumInstalled()
                || Minecraft.getMinecraft().gameSettings.showDebugInfo
                || !Iris.getCurrentPack().isPresent()) {
            return;
        }

        FontRenderer font = Minecraft.getMinecraft().fontRenderer;

        List<String> warningLines = new ArrayList<>();
        warningLines.add("[" + Iris.MODNAME + "] Sodium isn't installed; you will have poor performance.");
        warningLines.add("[" + Iris.MODNAME + "] Install Sodium if you want to run benchmarks or get higher FPS!");

        for (int i = 0; i < warningLines.size(); ++i) {
            String string = warningLines.get(i);

            final int lineHeight = 9;
            final int lineWidth = font.getStringWidth(string);
            final int y = 2 + lineHeight * i;

            GuiComponent.fill(poseStack, 1, y - 1, 2 + lineWidth + 1, y + lineHeight - 1, 0x9050504E);
            font.drawStringWithShadow(string, 2.0F, y, 0xFFFF55);
        }
    }

    @Inject(method = "renderVignette", at = @At("HEAD"), cancellable = true)
    private void iris$disableVignetteRendering(Entity entity, CallbackInfo ci) {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();

        if (pipeline != null && !pipeline.shouldRenderVignette()) {
            // we need to set up the GUI render state ourselves if we cancel the vignette
            GlStateManager.enableDepth();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);

            ci.cancel();
        }
    }
}
