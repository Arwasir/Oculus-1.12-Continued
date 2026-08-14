package net.coderbot.iris.mixin.sky;

import net.coderbot.iris.Iris;
import net.coderbot.iris.shaderpack.CloudSetting;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Allows the current pipeline to override the cloud rendering setting.
 * <p>
 * Mirrors Iris 1.16.5 MixinOptions_CloudsOverride (which overrides GameSettings.getCloudsType):
 * <ul>
 * <li>clouds=OFF suppresses the vanilla clouds. Packs that render their own clouds in the composite
 * (e.g. Sildur's volumetric clouds) set clouds=OFF in shaders.properties; without this override the
 * vanilla clouds still render through the CLOUDS phase (gbuffers_clouds) and double up with the
 * pack's clouds.</li>
 * <li>clouds=FAST/FANCY force the vanilla clouds on so they render through the shader even when the
 * user has clouds disabled in the video settings.</li>
 * <li>clouds=DEFAULT leaves the vanilla behavior untouched.</li>
 * </ul>
 * <p>
 * 1.12.2 port: GameSettings.shouldRenderClouds() returns int (0=OFF, 1=FAST, 2=FANCY) and already
 * mirrors the render-distance check (renderDistanceChunks >= 4 ? clouds : 0), so unlike the 1.16.5
 * version there is no need to re-implement that check here.
 * <p>
 * Note: unlike the other sky mixins this one uses remap = true (default) so the Mixin AP adds the
 * shouldRenderClouds -> func_xxx mapping to the refmap; the production (reobf'd) jar runs against
 * SRG names and a remap = false injection would silently never apply.
 */
@Mixin(targets = "net.minecraft.client.settings.GameSettings")
public class MixinOptions_CloudsOverride {
    @Shadow
    public int renderDistanceChunks;

    @Inject(method = "shouldRenderClouds", at = @At("HEAD"), cancellable = true)
    private void iris$overrideClouds(CallbackInfoReturnable<Integer> cir) {
        // Vanilla does not render clouds on low render distances; mirror that check
        // when injecting at the head.
        if (renderDistanceChunks < 4) {
            return;
        }

        Iris.getPipelineManager().getPipeline().ifPresent(pipeline -> {
            CloudSetting setting = pipeline.getCloudSetting();

            switch (setting) {
                case OFF:
                    cir.setReturnValue(0);
                    return;
                case FAST:
                    cir.setReturnValue(1);
                    return;
                case FANCY:
                    cir.setReturnValue(2);
            }
        });
    }
}