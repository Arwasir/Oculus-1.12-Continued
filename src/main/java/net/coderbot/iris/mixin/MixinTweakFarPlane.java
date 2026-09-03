package net.coderbot.iris.mixin;

import net.coderbot.iris.Iris;
import net.minecraft.client.renderer.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Doubles the far clip plane to match OptiFine behavior.
 * <p>
 * Without this, the vanilla far plane clips the shader pack's sky dome, creating a
 * visible plane at the clip boundary. OptiFine doubles the far plane so that the sky
 * dome (and water reflections) render correctly.
 * <p>
 * 1.12.2 port: hooks EntityRenderer.setupCameraTransform via @ModifyArg on the
 * gluPerspective call that sets the far plane (parameter index 3).
 * The vanilla call is: Project.gluPerspective(fov, aspect, 0.05F, farPlaneDistance * SQRT_2)
 * OptiFine doubles the far plane factor, so we double the 4th argument.
 */
@Mixin(EntityRenderer.class)
public class MixinTweakFarPlane {
    @ModifyArg(method = "setupCameraTransform", index = 3,
            at = @At(value = "INVOKE",
                    target = "Lorg/lwjgl/util/glu/Project;gluPerspective(FFFF)V",
                    remap = false),
            require = 0)
    private float iris$tweakFarPlane(float farPlane) {
        if (!Iris.getCurrentPack().isPresent()) {
            return farPlane;
        }

        // Double the far plane to match OptiFine behavior.
        // This prevents the sky dome from being clipped at the vanilla far plane boundary.
        return farPlane * 2.0F;
    }
}
