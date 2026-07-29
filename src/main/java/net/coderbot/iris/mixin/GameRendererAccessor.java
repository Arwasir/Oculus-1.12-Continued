package net.coderbot.iris.mixin;

import net.minecraft.client.renderer.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(EntityRenderer.class)
public interface GameRendererAccessor {
    @Accessor("renderHand")
    boolean getRenderHand();

    @Invoker("setupCameraTransform")
    void invokeSetupCameraTransform(float partialTicks, int pass);
}
