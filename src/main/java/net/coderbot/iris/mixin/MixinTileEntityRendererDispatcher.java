package net.coderbot.iris.mixin;

import net.coderbot.iris.Iris;
import net.coderbot.iris.pipeline.WorldRenderingPhase;
import net.coderbot.iris.shadows.ShadowRenderingState;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.tileentity.TileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Gates block-entity rendering during the shadow pass.
 *
 * <p>The fork (net.oculus) uses a similar mixin to cancel block entities that
 * the shader pack doesn't want in the shadow map.  Without this mixin every
 * block entity (chests, signs, banners, etc.) would be rendered into the shadow
 * FBO even when the pack sets {@code shadow.noBlockEntities=true}.</p>
 *
 * <p>The 3-arg {@code render(TileEntity, float, int)} is the entry point called
 * from the vanilla tile-entity loop inside {@code RenderGlobal.renderEntities}.
 * Cancelling at HEAD prevents the renderer from looking up the
 * {@code TileEntitySpecialRenderer} — the entity is never drawn.</p>
 */
@Mixin(targets = "net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher")
public class MixinTileEntityRendererDispatcher {

    /**
     * HEAD-inject on {@code render(TileEntity, float, int)}.
     * During the shadow pass, cancels block entities that the shader pack doesn't
     * want rendered into the shadow map.
     */
    @Inject(method = "render(Lnet/minecraft/tileentity/TileEntity;FI)V",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void iris$shadowBlockEntityFilter(TileEntity tileentityIn,
                                              float partialTicks,
                                              int destroyStage,
                                              CallbackInfo ci) {
        if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()
                && !ShadowRenderingState.shouldRenderBlockEntities()) {
            ci.cancel();
        }
    }

    // Restored from the build-2156 reference: block entities render inside their own
    // BLOCK_ENTITIES phase; the previous phase is restored at RETURN.
    @Unique
    private WorldRenderingPhase iris$savedPhase;

    @Inject(method = "render(Lnet/minecraft/tileentity/TileEntity;FI)V",
            at = @At("HEAD"), require = 1)
    private void iris$beginBlockEntities(TileEntity tileentityIn,
                                         float partialTicks,
                                         int destroyStage,
                                         CallbackInfo ci) {
        iris$savedPhase = Iris.getPipelineManager().getPipeline()
                .map(p -> p.getPhase())
                .orElse(null);
        Iris.getPipelineManager().getPipeline().ifPresent(p ->
                p.setPhase(WorldRenderingPhase.BLOCK_ENTITIES));
    }

    @Inject(method = "render(Lnet/minecraft/tileentity/TileEntity;FI)V",
            at = @At("RETURN"), require = 1)
    private void iris$endBlockEntities(TileEntity tileentityIn,
                                       float partialTicks,
                                       int destroyStage,
                                       CallbackInfo ci) {
        if (iris$savedPhase != null) {
            WorldRenderingPhase restore = iris$savedPhase;
            Iris.getPipelineManager().getPipeline().ifPresent(p -> p.setPhase(restore));
        }
    }
}
