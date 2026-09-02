package net.coderbot.iris.mixin.entity_render_context;

import it.unimi.dsi.fastutil.objects.Object2IntFunction;
import net.coderbot.batchedentityrendering.impl.Groupable;
import net.coderbot.iris.block_rendering.BlockRenderingSettings;
import net.coderbot.iris.Iris;
import net.coderbot.iris.layer.EntityRenderStateShard;
import net.coderbot.iris.layer.OuterWrappedRenderType;
import net.coderbot.iris.mixin.GlStateManagerAccessor;
import net.coderbot.iris.shaderpack.materialmap.NamespacedId;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Wraps entity rendering functions in order to create additional render layers
 * that provide context to shaders about what entity is currently being
 * rendered.
 */
@Mixin(RenderManager.class)
public class MixinRenderManager {
    // [ENT] probe throttle for the reload-induced "mobs glow / player vanishes" bug (Cluster C).
    private static int entProbeCount = 0;
    // Inject after MatrixStack#push since at this point we know that most cancellation checks have already passed.
    @ModifyVariable(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER),
            allow = 1, require = 1)
    private MultiBufferSource iris$beginEntityRender(MultiBufferSource bufferSource, Entity entity) {
        if (!(bufferSource instanceof Groupable)) {
            // Fully batched entity rendering is not being used, do not use this wrapper!!!
            return bufferSource;
        }

        ResourceLocation entityId = EntityList.getKey(entity);

        Object2IntFunction<NamespacedId> entityIds = BlockRenderingSettings.INSTANCE.getEntityIds();

        if (entityIds == null) {
            // [ENT] probe: entityIds null => wrapper skipped => entity renders without the Iris
            // shader context. Prime suspect for the reload-induced "mobs glow / player vanishes" bug.
            if (entProbeCount < 10) {
                Iris.logger.info("[ENT] entityIds NULL (wrapper skipped) for {}", entityId);
                entProbeCount++;
            }
            return bufferSource;
        }

        int intId = entityIds.getInt(new NamespacedId(entityId.getNamespace(), entityId.getPath()));
        RenderStateShard phase = EntityRenderStateShard.forId(intId);

        // [ENT] probe: snapshot GL state at entity-render start to diagnose the reload-induced
        // glow / player-vanish (Cluster C). Entity renderers assume defaults (mc-source): active
        // unit 0, full-res viewport, blend OFF. Fire only on anomaly so the log stays readable and
        // post-reload leaks are still caught (entProbeCount is not reset on reload).
        int activeUnit = GlStateManagerAccessor.getActiveTexture();
        boolean blendOn = org.lwjgl.opengl.GL11.glGetBoolean(org.lwjgl.opengl.GL11.GL_BLEND);
        if (entProbeCount < 20 && (intId < 0 || activeUnit != OpenGlHelper.defaultTexUnit || blendOn)) {
            java.nio.IntBuffer vp = org.lwjgl.BufferUtils.createIntBuffer(4);
            org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_VIEWPORT, vp);
            int fbo = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_FRAMEBUFFER_BINDING);
            Iris.logger.info("[ENT] entity={} intId={} activeUnit={} viewport={},{},{},{} blend={} fbo={}",
                entityId, intId, activeUnit, vp.get(0), vp.get(1), vp.get(2), vp.get(3), blendOn, fbo);
            entProbeCount++;
        }

        MultiBufferSource wrapped = new MultiBufferSource() {
            @Override
            public BufferBuilder getBuffer(net.minecraft.client.renderer.RenderType type) {
                return bufferSource.getBuffer(OuterWrappedRenderType.wrapExactlyOnce("iris:is_entity", type, phase));
            }
        };
        return wrapped;
    }
}