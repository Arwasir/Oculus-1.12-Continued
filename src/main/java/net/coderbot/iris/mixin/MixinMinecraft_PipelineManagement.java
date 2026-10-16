package net.coderbot.iris.mixin;

import net.coderbot.iris.Iris;
import net.coderbot.iris.shaderpack.DimensionId;
import net.coderbot.iris.shaderpack.materialmap.NamespacedId;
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
            Iris.getPipelineManager().preparePipeline(iris$dimensionOf(worldClientIn));
        }
    }

    // Restored from the build-2156 reference: the pipeline to prepare is decided by the
    // incoming world's dimension, not by the (already left) current world's.
    private static NamespacedId iris$dimensionOf(WorldClient world) {
        int dimId = world.provider.getDimension();

        if (dimId == 0) {
            return DimensionId.OVERWORLD;
        } else if (dimId == -1) {
            return DimensionId.NETHER;
        } else if (dimId == 1) {
            return DimensionId.END;
        } else {
            return new NamespacedId("minecraft", world.provider.getDimensionType().getName());
        }
    }
}
