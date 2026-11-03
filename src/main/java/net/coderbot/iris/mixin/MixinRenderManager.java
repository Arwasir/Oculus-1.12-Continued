package net.coderbot.iris.mixin;

import it.unimi.dsi.fastutil.objects.Object2IntFunction;
import net.coderbot.iris.Iris;
import net.coderbot.iris.block_rendering.BlockRenderingSettings;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.coderbot.iris.shaderpack.materialmap.NamespacedId;
import net.coderbot.iris.shadows.ShadowRenderingState;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.item.EntityFallingBlock;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.entity.passive.EntityChicken;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.FloatBuffer;
import java.util.HashSet;
import java.util.Set;

/**
 * Gates entity rendering during the shadow pass.
 *
 * <p>The fork (net.oculus) uses this mixin for two purposes:</p>
 * <ol>
 *   <li>Cancels entities that the shader pack doesn't want in the shadow map
 *       ({@code shouldRenderEntity}), and</li>
 *   <li>Captures the current entity id for uniform lookup.</li>
 * </ol>
 *
 * <p>In this port we implement (1) only; the entity id capture is already handled
 * by {@code EntityRenderStateShard} in the main pass.  During the shadow pass the
 * vanilla entity loop ({@code RenderGlobal.renderEntities}) calls
 * {@code renderEntityStatic} for every entity; this inject cancels any entity that
 * fails the shadow pack's filtering.  The cancel propagates through the vanilla
 * rendering pipeline so that the entity's model is never uploaded — no wasted GPU
 * work.</p>
 *
 * <p>Restored 2026-09-27 (R2): the whole filter was dropped from the tree before
 * the b2e622b73 snapshot (leaving an empty shell), so pack shadow-entity flags
 * were silently ignored. Targets verified against the 1.12.2 decompile
 * (RenderManager:349/435) before restoring.</p>
 */
@Mixin(targets = "net.minecraft.client.renderer.entity.RenderManager")
public class MixinRenderManager {

    @Shadow
    private boolean renderShadow;

    /**
     * 2026-10-21: the user still sees the vanilla entity "blob" shadow under a
     * pack that supplies its own shadow map, and the fork (net.oculus, same
     * 1.12.2 codebase) suppresses it with exactly this redirect. The redirect
     * rather than a HEAD-cancel on {@code Render#doRenderShadowAndFire} is
     * deliberate: that method also draws the fire overlay, so cancelling it
     * wholesale would delete burning entities' flames. Toggling
     * {@code renderShadow} for the duration of the call removes only the shadow.
     */
    @Redirect(
            method = "renderEntity(Lnet/minecraft/entity/Entity;DDDFFZ)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/Render;doRenderShadowAndFire(Lnet/minecraft/entity/Entity;DDDFF)V"
            ),
            require = 1)
    private void iris$maybeSuppressVanillaEntityShadow(Render<Entity> renderer, Entity entity, double x, double y,
                                                      double z, float entityYaw, float partialTicks) {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();

        if (pipeline != null && pipeline.shouldDisableVanillaEntityShadows()) {
            boolean previousRenderShadow = this.renderShadow;
            this.renderShadow = false;
            try {
                renderer.doRenderShadowAndFire(entity, x, y, z, entityYaw, partialTicks);
            } finally {
                this.renderShadow = previousRenderShadow;
            }
            return;
        }

        renderer.doRenderShadowAndFire(entity, x, y, z, entityYaw, partialTicks);
    }

    /**
     * HEAD-inject on {@code renderEntityStatic(Entity, float, boolean)}.
     * During the shadow pass, cancels entities that the shader pack doesn't
     * want rendered into the shadow map.
     */
    @Inject(method = "renderEntityStatic", at = @At("HEAD"), cancellable = true, require = 1)
    private void iris$shadowEntityFilter(Entity entityIn, float partialTicks,
                                         boolean p_188388_3_, CallbackInfo ci) {
        if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()
                && !ShadowRenderingState.shouldRenderEntity(entityIn)) {
            ci.cancel();
        }
    }

    /**
     * HEAD-inject on {@code renderMultipass(Entity, float)}.
     * Same filtering as {@code renderEntityStatic} — the multipass path is used
     * for translucent entity overlays; it must respect the same shadow filtering.
     */
    @Inject(method = "renderMultipass", at = @At("HEAD"), cancellable = true, require = 1)
    private void iris$shadowMultipassFilter(Entity entityIn, float partialTicks,
                                            CallbackInfo ci) {
        if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()
                && !ShadowRenderingState.shouldRenderEntity(entityIn)) {
            ci.cancel();
        }
    }

    @Unique
    private static boolean iris$loggedFallingBlock = false;

    // TEMPORARY 2026-10-23: entity texture binding probe. Remove with the other
    // [ENTTEX] instrumentation after the chicken/skeleton diagnosis.
    @Unique
    private static final Set<String> iris$loggedEntityTexturePoints = new HashSet<>();

    @Unique
    private static void iris$probeEntityTexture(Entity entity, String point) {
        if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
            return;
        }

        if (!(entity instanceof EntityChicken) && !(entity instanceof EntitySkeleton)) {
            return;
        }

        String entityClass = entity.getClass().getSimpleName();

        if (!iris$loggedEntityTexturePoints.add(entityClass + ":" + point)) {
            return;
        }

        int rawActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        int trackedActive = GlStateManagerAccessor.getActiveTexture();

        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        int bind0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        FloatBuffer textureMatrix = BufferUtils.createFloatBuffer(16);
        GL11.glGetFloat(GL11.GL_TEXTURE_MATRIX, textureMatrix);

        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        int bind1 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL13.glActiveTexture(rawActive);

        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();

        Iris.logger.info("[ENTTEX] point={} class={} id={} entityId={} phase={} rawActive={} trackedActive={} bind0={} bind1={} program={} texMat0=[{},{},{},{},{},{},{},{},{},{},{},{},{},{},{},{}]",
                point, entityClass, entity.getEntityId(), iris$getEntityId(entity),
                pipeline == null ? "null" : pipeline.getPhase(),
                rawActive, trackedActive, bind0, bind1,
                GlStateManager.glGetInteger(GL20.GL_CURRENT_PROGRAM),
                textureMatrix.get(0), textureMatrix.get(1), textureMatrix.get(2), textureMatrix.get(3),
                textureMatrix.get(4), textureMatrix.get(5), textureMatrix.get(6), textureMatrix.get(7),
                textureMatrix.get(8), textureMatrix.get(9), textureMatrix.get(10), textureMatrix.get(11),
                textureMatrix.get(12), textureMatrix.get(13), textureMatrix.get(14), textureMatrix.get(15));
    }

    /**
     * 1.12.2 has no per-entity RenderType wrapper, so the modern
     * {@code entity_render_context.MixinRenderManager} never runs and
     * {@code entityId} stayed at its initial -1. Capture the registry name here,
     * before the entity renderer builds its buffer. ProgramUniforms now refreshes
     * dynamic uniforms when the program is bound, so the value lands in the
     * entity program rather than whichever program happened to be active.
     *
     * <p>The one-shot [FALLING] probe is TEMPORARY: it records the state a
     * falling sand entity inherits at pass 0. Kill criteria are written in
     * docs/agent-handoff.md — blend=true or phase!=ENTITIES means state/phase
     * leakage; depthMask=false means inherited translucent state; a normal
     * state points at the BLOCK vertex format / program attributes instead.</p>
     */
    @Inject(method = "renderEntityStatic", at = @At("HEAD"), require = 1)
    private void iris$beginEntityContext(Entity entityIn, float partialTicks,
                                         boolean p_188388_3_, CallbackInfo ci) {
        int entityId = iris$getEntityId(entityIn);
        CapturedRenderingState.INSTANCE.setCurrentEntity(entityId);
        iris$probeEntityTexture(entityIn, "HEAD");

        if (iris$loggedFallingBlock || ShadowRenderingState.areShadowsCurrentlyBeingRendered()
                || !(entityIn instanceof EntityFallingBlock)) {
            return;
        }

        iris$loggedFallingBlock = true;
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();

        Iris.logger.info("[FALLING] pos={},{},{} phase={} shadow=false blend={} depthMask={} cull={} programBeforeDraw={} entityId={}",
                entityIn.posX, entityIn.posY, entityIn.posZ,
                pipeline == null ? "null" : pipeline.getPhase(),
                GL11.glIsEnabled(GL11.GL_BLEND),
                GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK),
                GL11.glIsEnabled(GL11.GL_CULL_FACE),
                GlStateManager.glGetInteger(GL20.GL_CURRENT_PROGRAM),
                entityId);
    }

    @Inject(method = "renderEntityStatic", at = @At("RETURN"), require = 1)
    private void iris$endEntityContext(Entity entityIn, float partialTicks,
                                       boolean p_188388_3_, CallbackInfo ci) {
        iris$probeEntityTexture(entityIn, "RETURN");
        CapturedRenderingState.INSTANCE.setCurrentEntity(-1);
    }

    @Inject(method = "renderMultipass", at = @At("HEAD"), require = 1)
    private void iris$beginMultipassContext(Entity entityIn, float partialTicks, CallbackInfo ci) {
        CapturedRenderingState.INSTANCE.setCurrentEntity(iris$getEntityId(entityIn));
        iris$probeEntityTexture(entityIn, "MULTIPASS_HEAD");
    }

    @Inject(method = "renderMultipass", at = @At("RETURN"), require = 1)
    private void iris$endMultipassContext(Entity entityIn, float partialTicks, CallbackInfo ci) {
        iris$probeEntityTexture(entityIn, "MULTIPASS_RETURN");
        CapturedRenderingState.INSTANCE.setCurrentEntity(-1);
    }

    @Unique
    private static int iris$getEntityId(Entity entity) {
        Object2IntFunction<NamespacedId> entityIds = BlockRenderingSettings.INSTANCE.getEntityIds();

        if (entityIds == null) {
            return -1;
        }

        ResourceLocation key = EntityList.getKey(entity);

        if (key == null) {
            return -1;
        }

        return entityIds.getInt(new NamespacedId(key.getNamespace(), key.getPath()));
    }
}
