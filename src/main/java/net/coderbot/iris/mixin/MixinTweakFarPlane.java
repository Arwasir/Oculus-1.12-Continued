package net.coderbot.iris.mixin;

import net.coderbot.iris.Iris;
import net.minecraft.client.renderer.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Tweaks the far plane of the projection matrix to match OptiFine.
 * <p>
 * OptiFine reduces the far plane from 4× to 2× render distance with a minimum floor.
 * Shaderpacks rely on this behavior for correct water reflections and sky rendering.
 * <p>
 * 1.12.2 port: hooks EntityRenderer.setupCameraTransform via @ModifyArg on the
 * gluPerspective call that sets the far plane (parameter index 3).
 */
@Mixin(EntityRenderer.class)
public class MixinTweakFarPlane {
    @Shadow
    private float farPlaneDistance;

    @ModifyArg(method = "setupCameraTransform", index = 3,
            at = @At(value = "INVOKE",
                    target = "Lorg/lwjgl/util/glu/Project;gluPerspective(FFFF)V",
                    remap = false))
    private float iris$tweakFarPlane(float farPlane) {
        if (!Iris.getCurrentPack().isPresent()) {
            return farPlane;
        }

        // Apply OptiFine-style far plane reduction: halve the distance with a minimum floor.
        // The vanilla far plane is farPlaneDistance * SQRT_2. We reduce it to match OptiFine's
        // behavior which uses farPlaneDistance * 0.5 * SQRT_2 ≈ farPlaneDistance * 0.707.
        // The minimum floor of 43.25 corresponds to a minimum far plane of ~61 blocks.
        float tweaked = this.farPlaneDistance * 0.5F * (float) Math.sqrt(2.0);
        tweaked = Math.max(43.25F * (float) Math.sqrt(2.0), tweaked);
        return tweaked;
    }
}
