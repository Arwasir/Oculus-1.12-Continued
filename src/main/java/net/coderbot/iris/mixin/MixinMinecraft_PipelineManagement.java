package net.coderbot.iris.mixin;

import net.coderbot.iris.Iris;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class MixinMinecraft_PipelineManagement {
    @Inject(method = "loadWorld(Lnet/minecraft/client/multiplayer/WorldClient;)V", at = @At("HEAD"), require = 0)
    public void iris$trackLastDimensionOnLeave(WorldClient worldClientIn, CallbackInfo ci) {
        Iris.lastDimension = Iris.getCurrentDimension();
    }

    @Inject(method = "loadWorld(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V", at = @At("HEAD"), require = 0)
    private void iris$trackLastDimensionOnLevelChange(WorldClient worldClientIn, String loadingMessage, CallbackInfo ci) {
        Iris.lastDimension = Iris.getCurrentDimension();
    }

    @Inject(method = "loadWorld(Lnet/minecraft/client/multiplayer/WorldClient;)V", at = @At("HEAD"), require = 0)
    private void iris$resetPipeline(WorldClient worldClientIn, CallbackInfo ci) {
        Iris.getPipelineManager().destroyPipeline();
        if (worldClientIn != null) {
            Iris.getPipelineManager().preparePipeline(Iris.getCurrentDimension());
        }
    }
}
