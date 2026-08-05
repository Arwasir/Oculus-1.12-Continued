package net.coderbot.iris.mixin;

import net.coderbot.iris.Iris;
import net.coderbot.iris.gl.program.Program;
import net.coderbot.iris.pipeline.WorldRenderingPhase;
import net.minecraft.client.renderer.ItemRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemRenderer.class)
public class MixinScreenEffectRenderer {
    @Unique
    private WorldRenderingPhase iris$savedPhase;

    @Inject(method = "renderOverlays", at = @At("HEAD"), require = 0)
    private void iris$beginScreenEffect(float partialTicks, CallbackInfo ci) {
        iris$savedPhase = Iris.getPipelineManager().getPipeline()
                .map(p -> p.getPhase()).orElse(null);
        if (iris$savedPhase != null) {
            Program.unbind();
            Iris.getPipelineManager().getPipeline().ifPresent(p -> p.setPhase(WorldRenderingPhase.NONE));
        }
    }

    @Inject(method = "renderOverlays", at = @At("RETURN"), require = 0)
    private void iris$endScreenEffect(float partialTicks, CallbackInfo ci) {
        if (iris$savedPhase != null) {
            Iris.getPipelineManager().getPipeline().ifPresent(p -> p.setPhase(iris$savedPhase));
        }
    }
}
