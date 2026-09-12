package net.coderbot.iris.pipeline;

import com.google.common.collect.ImmutableList;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.coderbot.iris.compat.sodium.wrapper.vertex.PoseStack;
import net.coderbot.iris.compat.sodium.wrapper.math.Matrix4f;
import net.coderbot.batchedentityrendering.impl.BatchingDebugMessageHelper;
import net.coderbot.batchedentityrendering.impl.DrawCallTrackingRenderBuffers;
import net.coderbot.batchedentityrendering.impl.RenderBuffersExt;
import net.coderbot.iris.Iris;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gui.option.IrisVideoSettings;
import net.coderbot.iris.shaderpack.OptionalBoolean;
import net.coderbot.iris.shaderpack.PackDirectives;
import net.coderbot.iris.shaderpack.PackShadowDirectives;
import net.coderbot.iris.shaderpack.ProgramSource;
import net.coderbot.iris.shadow.ShadowMatrices;
import net.coderbot.iris.shadows.CullingDataCache;
import net.coderbot.iris.shadows.ShadowRenderTargets;
import net.coderbot.iris.shadows.frustum.BoxCuller;
import net.coderbot.iris.shadows.frustum.CullEverythingFrustum;
import net.coderbot.iris.shadows.frustum.FrustumHolder;
import net.coderbot.iris.shadows.frustum.advanced.AdvancedShadowCullingFrustum;
import net.coderbot.iris.shadows.frustum.fallback.BoxCullingFrustum;
import net.coderbot.iris.shadows.frustum.fallback.NonCullingFrustum;
import net.coderbot.iris.uniforms.CameraUniforms;
import net.coderbot.iris.gl.program.Program;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.coderbot.iris.uniforms.CelestialUniforms;
import net.coderbot.iris.vendored.joml.Vector3d;
import net.coderbot.iris.vendored.joml.Vector4f;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.tileentity.TileEntity;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.ARBTextureSwizzle;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public class ShadowRenderer {
    public static Matrix4f MODELVIEW;
    public static Matrix4f PROJECTION;
    public static List<TileEntity> visibleBlockEntities;
    public static boolean ACTIVE = false;
    // TEMPORARY-DIAGNOSTIC 2026-09-12: bilateral kill for the behind-void/root-only
    // chunk corruption (issue #6). Hypothesis H1: the shadow-pass setupTerrain (or its
    // downstream: visibility swap / shared-culler frame stamps / rebuild gating)
    // corrupts main-pass chunk visibility. Kill: with this false (entity/block-entity
    // shadows keep running), a FRESH login renders full surroundings and turning
    // fills behind -> H1 CONFIRMED, bisect inside the terrain block next; symptoms
    // persist -> H1 DEAD, corrupter is elsewhere (ACTIVE window / entity loop).
    // Remove after verdict.
    public static boolean IRIS_SHADOW_TERRAIN_ENABLED = false;
    private static final ICamera NON_CULLING_CAMERA = new NonCullingCamera();
    private final float halfPlaneLength;
    private final float renderDistanceMultiplier;
    private final float entityShadowDistanceMultiplier;
    private final int resolution;
    private final float intervalSize;
    private final Float fov;
    private final ShadowRenderTargets targets;
    private final OptionalBoolean packCullingState;
    private final boolean shouldRenderTerrain;
    private final boolean shouldRenderTranslucent;
    private final boolean shouldRenderEntities;
    private final boolean shouldRenderPlayer;
    private final boolean shouldRenderBlockEntities;
    private final float sunPathRotation;
    private final RenderBuffers buffers;
    private final RenderBuffersExt renderBuffersExt;
    private final List<MipmapPass> mipmapPasses = new ArrayList<>();
    private final String debugStringOverall;
    private boolean packHasVoxelization;
    private FrustumHolder terrainFrustumHolder;
    private FrustumHolder entityFrustumHolder;

    // Callback set by the pipeline to bind the shadow entity program before entity rendering.
    // The pipeline calls beginPass(shadowPass) which binds both the shadow FBO (already bound)
    // and the shadow program. After entity rendering, beginPass(null) unbinds the program.
    private Runnable shadowEntityProgramBinder;
    // TEMPORARY [SHADOWPROG] probe throttle (~3s at 60fps shadow passes). Listed in
    // docs/agent-handoff.md cleanup. Kills the "Pass.program=null → fixed-function
    // shadow entities" theory either way.
    private int shadowProbeCounter = 0;
    // Frame counter for RenderGlobal.setupTerrain in the shadow pass. Vanilla's own counter
    // belongs to the main pass; reusing it would make Sodium treat shadow visibility as
    // already-computed for the frame.
    private int shadowFrameCounter = 0;
    private String debugStringTerrain = "(unavailable)";
    private int renderedShadowEntities = 0;
    private int renderedShadowBlockEntities = 0;
    private Profiler profiler;

    public ShadowRenderer(ProgramSource shadow, PackDirectives directives,
                          ShadowRenderTargets shadowRenderTargets) {

        this.profiler = Minecraft.getMinecraft().profiler;

        final PackShadowDirectives shadowDirectives = directives.getShadowDirectives();

        this.halfPlaneLength = shadowDirectives.getDistance();
        this.renderDistanceMultiplier = shadowDirectives.getDistanceRenderMul();
        this.entityShadowDistanceMultiplier = shadowDirectives.getEntityShadowDistanceMul();
        this.resolution = shadowDirectives.getResolution();
        this.intervalSize = shadowDirectives.getIntervalSize();
        this.shouldRenderTerrain = shadowDirectives.shouldRenderTerrain();
        this.shouldRenderTranslucent = shadowDirectives.shouldRenderTranslucent();
        this.shouldRenderEntities = shadowDirectives.shouldRenderEntities();
        this.shouldRenderPlayer = shadowDirectives.shouldRenderPlayer();
        this.shouldRenderBlockEntities = shadowDirectives.shouldRenderBlockEntities();

        debugStringOverall = "half plane = " + halfPlaneLength + " meters @ " + resolution + "x" + resolution;

        this.terrainFrustumHolder = new FrustumHolder();
        this.entityFrustumHolder = new FrustumHolder();

        this.fov = shadowDirectives.getFov();
        this.targets = shadowRenderTargets;

        if (shadow != null) {
            // Assume that the shader pack is doing voxelization if a geometry shader is detected.
            // Also assume voxelization if image load / store is detected.
            this.packHasVoxelization = shadow.getGeometrySource().isPresent();
            this.packCullingState = shadowDirectives.getCullingState();
        } else {
            this.packHasVoxelization = false;
            this.packCullingState = OptionalBoolean.DEFAULT;
        }

        this.sunPathRotation = directives.getSunPathRotation();

        this.buffers = new RenderBuffers();

        if (this.buffers instanceof RenderBuffersExt) {
            this.renderBuffersExt = (RenderBuffersExt) buffers;
        } else {
            this.renderBuffersExt = null;
        }

        configureSamplingSettings(shadowDirectives);
    }

    public static PoseStack createShadowModelView(float sunPathRotation, float intervalSize) {
        // Determine the camera position
        Vector3d cameraPos = CameraUniforms.getUnshiftedCameraPosition();

        double cameraX = cameraPos.x;
        double cameraY = cameraPos.y;
        double cameraZ = cameraPos.z;

        // Set up our modelview matrix stack
        PoseStack modelView = new PoseStack();
        ShadowMatrices.createModelViewMatrix(modelView, getShadowAngle(), intervalSize, sunPathRotation, cameraX, cameraY, cameraZ);

        return modelView;
    }

    private static WorldClient getLevel() {
        return Objects.requireNonNull(Minecraft.getMinecraft().world);
    }

    private static float getSkyAngle() {
        return getLevel().getWorldTime() / 24000.0F;
    }

    private static float getSunAngle() {
        float skyAngle = getSkyAngle();

        if (skyAngle < 0.75F) {
            return skyAngle + 0.25F;
        } else {
            return skyAngle - 0.75F;
        }
    }

    private static float getShadowAngle() {
        float shadowAngle = getSunAngle();

        if (!CelestialUniforms.isDay()) {
            shadowAngle -= 0.5F;
        }

        return shadowAngle;
    }

    public void setUsesImages(boolean usesImages) {
        this.packHasVoxelization = packHasVoxelization || usesImages;
    }

    /**
     * Set the callback that binds the shadow entity program before entity rendering.
     * Called by DeferredWorldRenderingPipeline.renderShadows() to wire up the shadow pass.
     */
    public void setShadowEntityProgramBinder(Runnable binder) {
        this.shadowEntityProgramBinder = binder;
    }

    private void configureSamplingSettings(PackShadowDirectives shadowDirectives) {
        final ImmutableList<PackShadowDirectives.DepthSamplingSettings> depthSamplingSettings =
                shadowDirectives.getDepthSamplingSettings();

        final ImmutableList<PackShadowDirectives.SamplingSettings> colorSamplingSettings =
                shadowDirectives.getColorSamplingSettings();

        GlStateManager.setActiveTexture(GL13.GL_TEXTURE4);

        configureDepthSampler(targets.getDepthTexture().getTextureId(), depthSamplingSettings.get(0));

        configureDepthSampler(targets.getDepthTextureNoTranslucents().getTextureId(), depthSamplingSettings.get(1));

        for (int i = 0; i < colorSamplingSettings.size(); i++) {
            int glTextureId = targets.get(i).getMainTexture();

            configureSampler(glTextureId, colorSamplingSettings.get(i));
        }

        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
    }

    private void configureDepthSampler(int glTextureId, PackShadowDirectives.DepthSamplingSettings settings) {
        if (settings.getHardwareFiltering()) {
            // We have to do this or else shadow hardware filtering breaks entirely!
            IrisRenderSystem.texParameteri(glTextureId, GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, 0x884E);
        }

        // Workaround for issues with old shader packs like Chocapic v4.
        // They expected the driver to put the depth value in z, but it's supposed to only
        // be available in r. So we set up the swizzle to fix that.
        IrisRenderSystem.texParameteriv(glTextureId, GL11.GL_TEXTURE_2D, ARBTextureSwizzle.GL_TEXTURE_SWIZZLE_RGBA,
                new int[]{GL11.GL_RED, GL11.GL_RED, GL11.GL_RED, GL11.GL_ONE});

        configureSampler(glTextureId, settings);
    }

    private void configureSampler(int glTextureId, PackShadowDirectives.SamplingSettings settings) {
        if (settings.getMipmap()) {
            int filteringMode = settings.getNearest() ? GL11.GL_NEAREST_MIPMAP_NEAREST : GL11.GL_LINEAR_MIPMAP_LINEAR;
            mipmapPasses.add(new MipmapPass(glTextureId, filteringMode));
        }

        if (!settings.getNearest()) {
            // Make sure that things are smoothed
            IrisRenderSystem.texParameteri(glTextureId, GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            IrisRenderSystem.texParameteri(glTextureId, GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        } else {
            IrisRenderSystem.texParameteri(glTextureId, GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            IrisRenderSystem.texParameteri(glTextureId, GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        }
    }

    private void generateMipmaps() {
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE4);

        for (MipmapPass mipmapPass : mipmapPasses) {
            setupMipmappingForTexture(mipmapPass.getTexture(), mipmapPass.getTargetFilteringMode());
        }

        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
    }

    private void setupMipmappingForTexture(int texture, int filteringMode) {
        IrisRenderSystem.generateMipmaps(texture, GL11.GL_TEXTURE_2D);
        IrisRenderSystem.texParameteri(texture, GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filteringMode);
    }

    private FrustumHolder createShadowFrustum(float renderMultiplier, FrustumHolder holder) {
        // TODO: Cull entities / block entities with Advanced Frustum Culling even if voxelization is detected.
        String distanceInfo;
        String cullingInfo;
        if ((packCullingState == OptionalBoolean.FALSE || packHasVoxelization) && packCullingState != OptionalBoolean.TRUE) {
            double distance = halfPlaneLength * renderMultiplier;

            String reason;

            if (packCullingState == OptionalBoolean.FALSE) {
                reason = "(set by shader pack)";
            } else /*if (packHasVoxelization)*/ {
                reason = "(voxelization detected)";
            }

            if (distance <= 0 || distance > Minecraft.getMinecraft().gameSettings.renderDistanceChunks * 16) {
                distanceInfo = Minecraft.getMinecraft().gameSettings.renderDistanceChunks * 16
                        + " blocks (capped by normal render distance)";
                cullingInfo = "disabled " + reason;
                return holder.setInfo(new NonCullingFrustum(), distanceInfo, cullingInfo);
            } else {
                distanceInfo = distance + " blocks (set by shader pack)";
                cullingInfo = "distance only " + reason;
                BoxCuller boxCuller = new BoxCuller(distance);
                holder.setInfo(new BoxCullingFrustum(boxCuller), distanceInfo, cullingInfo);
            }
        } else {
            BoxCuller boxCuller;

            double distance = halfPlaneLength * renderMultiplier;
            String setter = "(set by shader pack)";

            if (renderMultiplier < 0) {
                distance = IrisVideoSettings.shadowDistance * 16;
                setter = "(set by user)";
            }

            if (distance >= Minecraft.getMinecraft().gameSettings.renderDistanceChunks * 16) {
                distanceInfo = Minecraft.getMinecraft().gameSettings.renderDistanceChunks * 16
                        + " blocks (capped by normal render distance)";
                boxCuller = null;
            } else {
                distanceInfo = distance + " blocks " + setter;

                if (distance == 0.0) {
                    cullingInfo = "no shadows rendered";
                    holder.setInfo(new CullEverythingFrustum(), distanceInfo, cullingInfo);
                    // Upstream parity: without this return a BoxCuller(0) advanced frustum
                    // would be built below instead of culling everything.
                    return holder;
                }

                boxCuller = new BoxCuller(distance);
            }

            cullingInfo = "Advanced Frustum Culling enabled";

            Vector4f shadowLightPosition = new CelestialUniforms(sunPathRotation).getShadowLightPositionInWorldSpace();

            net.coderbot.iris.vendored.joml.Vector3f shadowLightVectorFromOrigin =
                    new net.coderbot.iris.vendored.joml.Vector3f(shadowLightPosition.x(), shadowLightPosition.y(), shadowLightPosition.z());

            shadowLightVectorFromOrigin.normalize();

            // NB: CapturedRenderingState holds the sodium WRAPPER Matrix4f (delegate around
            // vendored JOML), NOT a Matrix4fAccess. MixinMatrix4f targets m00..m33 fields that
            // this wrapper does not have (it was written against a different Matrix4f), is
            // unregistered, and must stay that way — the (Matrix4fAccess)(Object) double-cast
            // compiled but threw ClassCastException at runtime (crash 2026-09-12 15:46).
            // Convert via the public delegate API like CelestialUniforms does.
            return holder.setInfo(new AdvancedShadowCullingFrustum(CapturedRenderingState.INSTANCE.getGbufferModelView().copy().getDelegate(),
                    CapturedRenderingState.INSTANCE.getGbufferProjection().copy().getDelegate(), shadowLightVectorFromOrigin, boxCuller), distanceInfo, cullingInfo);

        }

        return holder;
    }

    private void setupGlState(float[] projMatrix) {
        // Set up our projection matrix and load it into the legacy matrix stack
        IrisRenderSystem.setupProjectionMatrix(projMatrix);

        // Disable backface culling
        // This partially works around an issue where if the front face of a mountain isn't visible, it casts no
        // shadow.
        //
        // However, it only partially resolves issues of light leaking into caves.
        //
        // TODO: Better way of preventing light from leaking into places where it shouldn't
        GlStateManager.disableCull();
    }

    private void restoreGlState() {
        // Restore backface culling
        GlStateManager.enableCull();

        // Make sure to unload the projection matrix
        IrisRenderSystem.restoreProjectionMatrix();
    }

    private void copyPreTranslucentDepth() {
        profiler.startSection("translucent depth copy");

        targets.copyPreTranslucentDepth();
    }

    // TEMPORARY: shadow entity/player passes disabled on 1.12.2 — renderShadows is never
    // invoked from the live pipeline (MixinLevelRenderer.iris$renderTerrainShadows is a no-op),
    // so these helpers (only called from renderShadows) are dead. Kept removed to drop the
    // LevelRenderer stub dependency.


    private void renderBlockEntities(MultiBufferSource.BufferSource bufferSource, PoseStack modelView, double cameraX, double cameraY, double cameraZ, float tickDelta, boolean hasEntityFrustum) {
        profiler.startSection("build blockentities");

        int shadowBlockEntities = 0;
        BoxCuller culler = null;
        if (hasEntityFrustum) {
            culler = new BoxCuller(halfPlaneLength * (renderDistanceMultiplier * entityShadowDistanceMultiplier));
            culler.setPosition(cameraX, cameraY, cameraZ);
        }

        for (TileEntity entity : visibleBlockEntities) {
            BlockPos pos = entity.getPos();
            if (hasEntityFrustum) {
                if (culler.isCulled(pos.getX() - 1, pos.getY() - 1, pos.getZ() - 1, pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1)) {
                    continue;
                }
            }
            modelView.pushPose();
            modelView.translate(pos.getX() - cameraX, pos.getY() - cameraY, pos.getZ() - cameraZ);
            TileEntityRendererDispatcher.instance.render(entity, tickDelta, -1);
            modelView.popPose();

            shadowBlockEntities++;
        }

        renderedShadowBlockEntities = shadowBlockEntities;

        profiler.endSection();
    }

    // Phase A of the 1.12.2 shadow pass: render ENTITIES and BLOCK ENTITIES into the shadow
    // depth map from the light's point of view. Terrain shadows (Phase B) require driving the
    // Sodium/RenderGlobal terrain path into the shadow FBO, which is a separate, harder change.
    //
    // The shadow modelview (createShadowModelView) is the light's VIEW matrix: it already
    // incorporates the camera/light translation (grid-snapped). Therefore entities and block
    // entities must be drawn at ABSOLUTE world coordinates, so we zero out the renderer's
    // relative-position offset (renderPosX/Y/Z and the tile-entity translation) rather than
    // feeding it the camera position (which would double-count the translation).
    public void renderShadows(ActiveRenderInfo playerCamera) {
        profiler.startSection("shadow_pass");

        if (halfPlaneLength <= 0.0f) {
            // Shadow distance of zero means no shadows; keep the depth cleared to "lit".
            targets.clearDepthToLit();
            profiler.endSection();
            return;
        }

        WorldClient world = getLevel();
        if (world == null) {
            targets.clearDepthToLit();
            profiler.endSection();
            return;
        }

        // TEMPORARY [SHADOW] probe: confirm the pass actually runs and with what settings.
        net.coderbot.iris.Probe.log("SHADOW", "[SHADOW] renderShadows entered: halfPlane=" + halfPlaneLength
                + " res=" + resolution + " ent=" + (shouldRenderEntities || shouldRenderPlayer)
                + " be=" + shouldRenderBlockEntities + " terrain=" + shouldRenderTerrain);

        float tickDelta = Minecraft.getMinecraft().getRenderPartialTicks();

        // Build the shadow view/projection matrices (light's point of view).
        float[] shadowProj = ShadowMatrices.createOrthoMatrix(halfPlaneLength);
        PoseStack modelViewPose = createShadowModelView(sunPathRotation, intervalSize);
        Matrix4f modelViewMatrix = modelViewPose.last().pose();

        // Save GL state we are about to mutate.
        int prevFb = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        IntBuffer viewportBuf = BufferUtils.createIntBuffer(16);
        GL11.glGetInteger(GL11.GL_VIEWPORT, viewportBuf);

        // Clear the shadow depth textures to "fully lit" (far), then bind the shadow FBO for rendering.
        targets.clearDepthToLit();
        targets.getDepthSourceFb().bind();
        GlStateManager.viewport(0, 0, resolution, resolution);

        // Publish the shadow matrices for downstream consumers (uniforms, mixins).
        ACTIVE = true;
        ShadowRenderer.PROJECTION = Matrix4f.fromFloatBuffer(FloatBuffer.wrap(shadowProj));
        ShadowRenderer.MODELVIEW = modelViewMatrix;

        // Projection: push + load ortho, disable backface culling.
        setupGlState(shadowProj);

        // Modelview: push + load the shadow camera matrix.
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        // LWJGL 2 requires a DIRECT FloatBuffer for glLoadMatrix (heap buffers fail BufferChecks.checkDirect).
        FloatBuffer mvBuf = BufferUtils.createFloatBuffer(16);
        modelViewMatrix.store(mvBuf);
        mvBuf.rewind();
        GL11.glLoadMatrix(mvBuf);

        // Entities + block entities are rendered through the vanilla renderEntities loop.
        // This mirrors the working fork (net.oculus): the Iris gbuffer entity program is bound
        // by the batched-entity layer system (MixinRenderManager -> EntityRenderStateShard ->
        // GbufferPrograms.beginEntities) when the model is drawn, and the batched draw is
        // FLUSHED inside renderEntities -- so it lands in the shadow FBO we bound above. A raw
        // rm.renderEntityStatic loop defers the batched flush until after we restore the FBO,
        // which is what sent entities to the screen ("2 windows") and left shadow depth empty.
        RenderManager rm = Minecraft.getMinecraft().getRenderManager();
        boolean prevRenderShadow = rm.isRenderShadow();
        rm.setRenderShadow(false);

        // The shadow modelview already incorporates the camera/light translation, so the render
        // position must be the camera position (the vanilla loop sets this itself, but we set it
        // explicitly). Do NOT zero it -- that double-counts the translation (old broken approach).
        net.coderbot.iris.vendored.joml.Vector3d camPos0 = CameraUniforms.getUnshiftedCameraPosition();
        rm.setRenderPosition(camPos0.x, camPos0.y, camPos0.z);

        RenderGlobal rg = Minecraft.getMinecraft().renderGlobal;
        Entity cameraEntity = Minecraft.getMinecraft().getRenderViewEntity();
        if (cameraEntity == null) {
            cameraEntity = Minecraft.getMinecraft().player;
        }

        // --- Terrain into the shadow map -------------------------------------------------
        // Until 2026-09-12 nothing ever rendered chunks into the shadow FBO: `shouldRenderTerrain`
        // was read from the pack directives and used only for logging, `createShadowFrustum` was
        // defined but never called, and `iris$renderTerrainShadows` is a no-op. The shadow depth
        // therefore held entities only, so nothing in the world cast a shadow. Packs that sample
        // the shadow map inside their shadow distance read "occluded" and shade the terrain black;
        // beyond that distance they fall back to unshadowed lighting, which is the hard-edged
        // near/far boundary visible in the 2026-09-12 screenshots and why Complementary
        // (shadowDist=256) looked uniformly black while BSL/Sildurs kept a lit far plane.
        //
        // Relictium overwrites RenderGlobal.renderBlockLayer to delegate to SodiumWorldRenderer,
        // and the shadow_map mixins (SwappableChunkRenderManager, MixinSodiumWorldRenderer,
        // MixinGameRendererContext) already swap the chunk lists and the MVP matrix while
        // ShadowRenderer.ACTIVE is set — so going through the vanilla entry points routes the
        // draw through the SHADOW chunk program that IrisChunkProgramOverrides already builds.
        //
        // Signatures taken from existing mixin targets in this tree, not guessed:
        //   RenderGlobal.setupTerrain(Lnet/minecraft/entity/Entity;DLnet/minecraft/client/renderer/culling/ICamera;IZ)V
        //   RenderGlobal.renderBlockLayer(Lnet/minecraft/util/BlockRenderLayer;DILnet/minecraft/entity/Entity;)I
        // The mixin handler `iris$captureVisibleBlockEntities` addAlls into this list
        // during setupTerrain below; it was never initialized (NPE every shadow frame,
        // 2026-09-12) which aborted the pass mid-setupTerrain and left chunk visibility
        // half-updated — the black streaks / missing chunks in the main pass.
        // Reset per shadow frame (upstream does the same).
        visibleBlockEntities = new ArrayList<>();
        // See IRIS_SHADOW_TERRAIN_ENABLED: diagnostic gate for issue #6.
        if (IRIS_SHADOW_TERRAIN_ENABLED && shouldRenderTerrain && rg != null && cameraEntity != null) {
            // Frustum construction is kept inside the pass guard and wrapped on its own:
            // culling is an optimisation, not a correctness requirement, so a failure
            // here falls back to a frustum that accepts everything (terrain still reaches
            // the shadow map) instead of aborting the whole shadow pass. Ported from the
            // 2026-09-12 archive build; the latent-fault warning there (dormant shadow
            // code going live) applies here too.
            ICamera shadowFrustum;
            try {
                createShadowFrustum(renderDistanceMultiplier, terrainFrustumHolder);
                shadowFrustum = terrainFrustumHolder.getFrustum();
            } catch (Throwable t) {
                Iris.logger.error("[Oculus] shadow frustum construction failed, "
                        + "falling back to NonCullingFrustum", t);
                terrainFrustumHolder.setInfo(new NonCullingFrustum(),
                        "fallback (frustum construction failed)", "disabled");
                shadowFrustum = terrainFrustumHolder.getFrustum();
            }

            if (shadowFrustum == null) {
                debugStringTerrain = "(no frustum)";
            } else {
                boolean spectator = Minecraft.getMinecraft().player != null
                        && Minecraft.getMinecraft().player.isSpectator();

                profiler.startSection("shadow_terrain");
                try {
                    rg.setupTerrain(cameraEntity, tickDelta, shadowFrustum, shadowFrameCounter++, spectator);

                    // Depth-only pass: SOLID plus both cutout layers so leaves and grass cast
                    // shaped shadows instead of solid boxes. TRANSLUCENT is deliberately skipped —
                    // the shadow map is depth-only here, so translucent geometry would write
                    // opaque occluders (documented limitation, matches other 1.12.2 backports).
                    rg.renderBlockLayer(BlockRenderLayer.SOLID, tickDelta, 0, cameraEntity);
                    rg.renderBlockLayer(BlockRenderLayer.CUTOUT_MIPPED, tickDelta, 0, cameraEntity);
                    rg.renderBlockLayer(BlockRenderLayer.CUTOUT, tickDelta, 0, cameraEntity);

                    debugStringTerrain = terrainFrustumHolder.getDistanceInfo();
                } catch (Throwable t) {
                    // A throw here would leave ACTIVE set and the shadow FBO bound for the rest
                    // of the frame, which looks like a totally broken pipeline rather than a
                    // missing shadow. Degrade to "no terrain shadows" instead.
                    debugStringTerrain = "(failed: " + t + ")";
                    Iris.logger.error("[Oculus] shadow terrain pass failed", t);
                } finally {
                    profiler.endSection();
                }
            }
        }

        int renderedEntities = 0;
        int renderedBlockEntities = 0;
        if ((shouldRenderEntities || shouldRenderPlayer || shouldRenderBlockEntities)
                && rg != null && cameraEntity != null) {
            // Publish per-entity filtering flags for the shadow pass.  RenderManagerMixin
            // and TileEntityRendererDispatcherMixin read these to skip entities that the
            // shader pack doesn't want in the shadow map.
            net.coderbot.iris.shadows.ShadowRenderingState.beginEntityFiltering(
                    shouldRenderEntities, shouldRenderPlayer, shouldRenderBlockEntities);

            // Non-culling camera: render every entity/TE near the player into the shadow map;
            // the ortho shadow projection clips anything outside the shadow range.
            //
            // Bind the shadow entity program (shadow.vsh/fsh) BEFORE entity rendering.
            // Without this, matchPass() returns early (isRenderingShadow=true) and no
            // program is bound → entities render with fixed-function → no shadow depth output.
            // The binder calls beginPass(shadowPass) which binds the shadow FBO (already bound,
            // no-op) and the shadow program. After rendering, beginPass(null) unbinds the
            // program while the shadow FBO stays bound.
            if (shadowEntityProgramBinder != null) {
                shadowEntityProgramBinder.run();
            }

            // Restore vanilla's assumed default texture unit: entity renderers bind
            // via renderEngine.bindTexture, which targets the CURRENT active unit
            // (Cluster A root cause; setupGlState never restores it).
            GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);

            // TEMPORARY [SHADOWPROG] probe (see field comment). Guarded counter avoids
            // per-frame glGetInteger sync stalls (perf lesson 2026-09-02).
            if ((shadowProbeCounter++ % 180) == 0) {
                int shadowProg = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
                int shadowUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE) - GL13.GL_TEXTURE0;
                net.coderbot.iris.Probe.log("SHADOWPROG", "beforeEntities prog=" + shadowProg + " unit=" + shadowUnit);
            }

            RenderHelper.enableStandardItemLighting();
            try {
                rg.renderEntities(cameraEntity, NON_CULLING_CAMERA, tickDelta);
            } finally {
                RenderHelper.disableStandardItemLighting();
                // Unbind the shadow program after entity rendering.
                // The pipeline will call beginPass(null) to fully clean up after renderShadows().
                // Here we only need to restore the GL state that entity rendering may have changed.
                net.coderbot.iris.gl.program.Program.unbind();
            }

            // Reset filtering flags (good hygiene; areShadowsCurrentlyBeingRendered() is
            // false by this point so the mixin gates wouldn't fire, but keep state clean).
            net.coderbot.iris.shadows.ShadowRenderingState.beginEntityFiltering(true, true, true);

            renderedEntities = world.loadedEntityList.size();
            renderedBlockEntities = world.loadedTileEntityList.size();
        }
        rm.setRenderShadow(prevRenderShadow);
        renderedShadowEntities = renderedEntities;
        renderedShadowBlockEntities = renderedBlockEntities;

        // Restore the render position so the main pass renders entities at the correct
        // camera-relative coordinates. The shadow pass needed renderPos = origin (the shadow
        // modelview already bakes in the camera/light translation); leaving it at 0 corrupts
        // the main-pass entity positions.
        net.coderbot.iris.vendored.joml.Vector3d camPos = CameraUniforms.getUnshiftedCameraPosition();
        rm.setRenderPosition(camPos.x, camPos.y, camPos.z);

        // Restore GL state.
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.popMatrix();
        restoreGlState();
        ACTIVE = false;

        // Restore viewport + framebuffer binding.
        GlStateManager.viewport(viewportBuf.get(0), viewportBuf.get(1), viewportBuf.get(2), viewportBuf.get(3));
        OpenGlHelper.glBindFramebuffer(GL30.GL_FRAMEBUFFER, prevFb);

        profiler.endSection();
    }

    public void addDebugText(List<String> messages) {
        if (IrisVideoSettings.getOverriddenShadowDistance(IrisVideoSettings.shadowDistance) == 0) {
            messages.add("[" + Iris.MODNAME + "] Shadow Maps: off, shadow distance 0");
            return;
        }

        messages.add("[" + Iris.MODNAME + "] Shadow Maps: " + debugStringOverall);
        messages.add("[" + Iris.MODNAME + "] Shadow Distance Terrain: " + terrainFrustumHolder.getDistanceInfo() + " Entity: " + entityFrustumHolder.getDistanceInfo());
        messages.add("[" + Iris.MODNAME + "] Shadow Culling Terrain: " + terrainFrustumHolder.getCullingInfo() + " Entity: " + entityFrustumHolder.getCullingInfo());
        messages.add("[" + Iris.MODNAME + "] Shadow Terrain: " + debugStringTerrain
                + (shouldRenderTerrain ? "" : " (no terrain) ") + (shouldRenderTranslucent ? "" : "(no translucent)"));
        messages.add("[" + Iris.MODNAME + "] Shadow Entities: " + getEntitiesDebugString());
        messages.add("[" + Iris.MODNAME + "] Shadow Block Entities: " + getBlockEntitiesDebugString());

        if (buffers instanceof DrawCallTrackingRenderBuffers && (shouldRenderEntities || shouldRenderPlayer)) {
            DrawCallTrackingRenderBuffers drawCallTracker = (DrawCallTrackingRenderBuffers) buffers;
            messages.add("[" + Iris.MODNAME + "] Shadow Entity Batching: " + BatchingDebugMessageHelper.getDebugMessage(drawCallTracker));
        }
    }

    private String getEntitiesDebugString() {
        return (shouldRenderEntities || shouldRenderPlayer) ? (renderedShadowEntities + "/" + Minecraft.getMinecraft().world.loadedEntityList.size()) : "disabled by pack";
    }

    private String getBlockEntitiesDebugString() {
        return shouldRenderBlockEntities ? (renderedShadowBlockEntities + "/" + Minecraft.getMinecraft().world.loadedTileEntityList.size()) : "disabled by pack";
    }

    private static class MipmapPass {
        private final int texture;
        private final int targetFilteringMode;

        public MipmapPass(int texture, int targetFilteringMode) {
            this.texture = texture;
            this.targetFilteringMode = targetFilteringMode;
        }

        public int getTexture() {
            return texture;
        }

        public int getTargetFilteringMode() {
            return targetFilteringMode;
        }
    }

    private static final class NonCullingCamera implements ICamera {
        @Override
        public void setPosition(double x, double y, double z) {
        }

        @Override
        public boolean isBoundingBoxInFrustum(AxisAlignedBB aabb) {
            return true;
        }
    }
}
