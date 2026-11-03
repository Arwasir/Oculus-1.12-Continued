package net.coderbot.iris.mixin.model;

import net.coderbot.iris.Iris;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 2026-10-21: the recurring native crash (nvoglv64, hs_err_pid20900) is
 * `glCallList` replaying an entity model display list in the main pass:
 *
 *   GL11.nglCallList <- ModelRenderer.render <- ModelBiped.render
 *   <- RenderLivingBase <- RenderManager <- RenderGlobal.renderEntities
 *   <- EntityRenderer.renderWorldPass
 *
 * Vanilla 1.12.2 compiles ModelRenderer geometry into a display list
 * (TexturedQuad.draw calls Tessellator.draw() inside glNewList), so every
 * replayed list embeds a glDrawArrays plus client-array state. The 1.12.2
 * Tessellator's BufferBuilder reallocates its direct ByteBuffer on growth and
 * drops the old one without freeing it (BufferBuilder.growBuffer:56-60), and a
 * display list is replayed long after the matrices/program/buffer state it was
 * compiled against have changed. Rather than guess which of those the driver
 * objects to, do not replay the list at all while the shader pipeline is
 * active: rebuild the same quads through the same TexturedQuad.draw path,
 * which emits the same draw calls immediately.
 *
 * The display list itself is still compiled (compileDisplayList is untouched),
 * so with the pipeline disabled the vanilla replay path remains in use. When
 * the pipeline is active the list is simply never called. The scale argument
 * is captured at the entry of render()/renderWithRotation() because the
 * redirect only receives the list id; rendering happens on the client thread
 * and the thread-local is saved/restored across the recursive childModels
 * calls.
 */
@Mixin(ModelRenderer.class)
public class MixinModelRenderer_ImmediateRender {
    @Unique
    private static final ThreadLocal<ModelRenderer> iris$currentRenderer = new ThreadLocal<>();
    @Unique
    private static final ThreadLocal<Float> iris$currentScale = new ThreadLocal<>();

    @Unique
    private ModelRenderer iris$previousRenderer;
    @Unique
    private float iris$previousScale = 1.0F;

    @Inject(method = "render(F)V", at = @At("HEAD"), require = 1)
    private void iris$pushRender(float scale, CallbackInfo ci) {
        this.iris$push(scale);
    }

    @Inject(method = "render(F)V", at = @At("RETURN"), require = 1)
    private void iris$popRender(float scale, CallbackInfo ci) {
        this.iris$pop();
    }

    @Inject(method = "renderWithRotation(F)V", at = @At("HEAD"), require = 1)
    private void iris$pushRotation(float scale, CallbackInfo ci) {
        this.iris$push(scale);
    }

    @Inject(method = "renderWithRotation(F)V", at = @At("RETURN"), require = 1)
    private void iris$popRotation(float scale, CallbackInfo ci) {
        this.iris$pop();
    }

    @Unique
    private void iris$push(float scale) {
        this.iris$previousRenderer = iris$currentRenderer.get();
        Float previousScale = iris$currentScale.get();
        this.iris$previousScale = previousScale == null ? 1.0F : previousScale;
        iris$currentRenderer.set((ModelRenderer) (Object) this);
        iris$currentScale.set(scale);
    }

    @Unique
    private void iris$pop() {
        if (this.iris$previousRenderer == null) {
            iris$currentRenderer.remove();
        } else {
            iris$currentRenderer.set(this.iris$previousRenderer);
        }

        iris$currentScale.set(this.iris$previousScale);
    }

    @Redirect(method = {"render(F)V", "renderWithRotation(F)V"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;callList(I)V"),
            require = 1)
    private static void iris$drawImmediate(int list) {
        ModelRenderer renderer = iris$currentRenderer.get();

        if (renderer == null || !Iris.getPipelineManager().getPipeline().isPresent()) {
            GlStateManager.callList(list);
            return;
        }

        float scale = iris$currentScale.get();
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();

        // Mirrors ModelRenderer.compileDisplayList, except that the per-quad
        // Tessellator.draw() calls in TexturedQuad.draw execute immediately
        // instead of being recorded into a display list.
        for (int i = 0; i < renderer.cubeList.size(); ++i) {
            renderer.cubeList.get(i).render(buffer, scale);
        }
    }
}
