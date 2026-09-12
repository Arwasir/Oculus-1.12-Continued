package net.coderbot.iris.mixin;

import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.minecraft.client.renderer.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Captures the vanilla fog color into {@link CapturedRenderingState} so the
 * {@code fogColor} shader uniform and the gbuffer clear color match what
 * vanilla/OptiFine present (instead of staying black, which made dome-clip
 * seams and lava/underwater tints black).
 *
 * <p>1.12.2 port rationale (2026-09-08): upstream captures this in
 * MixinFogRenderer from FogData; here the computed values live in
 * EntityRenderer.fogColorRed/Green/Blue (public, set by updateFogColor) and
 * are uploaded in setupFogColor, so capture at its RETURN. The black=true
 * branch (blindness/darkness) is mirrored exactly.
 *
 * <p>Mapping lesson (2026-09-08, startup crash): {@code @Shadow} FIELDS need a
 * refmap entry (MCP→SRG) to resolve in production, so this mixin uses the
 * default {@code remap = true} with a class reference (like the accessor
 * mixins). {@code remap = false} left fogColorRed unmapped and the game died
 * in Mixin APPLY with "@Shadow field was not located".
 */
@Mixin(EntityRenderer.class)
public class MixinEntityRenderer_FogColor {
    @Shadow
    public float fogColorRed;

    @Shadow
    public float fogColorGreen;

    @Shadow
    public float fogColorBlue;

    @Inject(method = "setupFogColor", at = @At("RETURN"), require = 0)
    private void iris$captureFogColor(boolean black, CallbackInfo ci) {
        if (black) {
            CapturedRenderingState.INSTANCE.setFogColor(0.0F, 0.0F, 0.0F);
        } else {
            CapturedRenderingState.INSTANCE.setFogColor(this.fogColorRed, this.fogColorGreen, this.fogColorBlue);
        }
    }
}
