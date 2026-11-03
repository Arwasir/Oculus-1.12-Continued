package net.coderbot.iris.compat.sodium.mixin.shadow_map;

import me.jellysquid.mods.sodium.client.render.GameRendererContext;
import net.coderbot.iris.shadows.ShadowRenderingState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import repack.joml.Matrix4f;

import java.nio.FloatBuffer;

/**
 * Allows the Iris shadow pass view-projection matrix to be used during shadow rendering instead of
 * the player view's model-view-projection. The value must be shadowProjection * shadowModelView:
 * the pack's shadow vertex shaders collapse (via shadowProjectionInverse/shadowModelViewInverse)
 * to exactly u_ModelViewProjectionMatrix * vertex, so this uniform carries the whole shadow transform
 * for sodium chunk draws (see ShadowRenderingState.getShadowModelViewProjection).
 */
@Mixin(value = GameRendererContext.class, remap = false)
public class MixinGameRendererContext {
    @Redirect(method = "getModelViewProjectionMatrix",
            at = @At(value = "INVOKE",
                    target = "Lrepack/joml/Matrix4f;get(Ljava/nio/FloatBuffer;)Ljava/nio/FloatBuffer;"))
    private static FloatBuffer iris$useShadowProjectionMatrix(Matrix4f instance, FloatBuffer buffer) {
        if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
            net.coderbot.iris.compat.sodium.wrapper.math.Matrix4f shadowMatrix = ShadowRenderingState.getShadowModelViewProjection();
            if (shadowMatrix != null) {
                shadowMatrix.store(buffer);
                return buffer;
            }
        }
        return instance.get(buffer);
    }
}
