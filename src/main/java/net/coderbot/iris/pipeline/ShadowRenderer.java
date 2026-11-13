package net.coderbot.iris.pipeline;

import com.google.common.collect.ImmutableList;
import net.minecraft.client.renderer.GlStateManager;
import net.coderbot.iris.compat.sodium.wrapper.vertex.PoseStack;
import net.coderbot.iris.compat.sodium.wrapper.math.Matrix4f;
import net.coderbot.batchedentityrendering.impl.BatchingDebugMessageHelper;
import net.coderbot.batchedentityrendering.impl.DrawCallTrackingRenderBuffers;
import net.coderbot.batchedentityrendering.impl.RenderBuffersExt;
import net.coderbot.iris.Iris;
import net.coderbot.iris.debug.GlErrorProbe;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gl.framebuffer.GlFramebuffer;
import net.coderbot.iris.gui.option.IrisVideoSettings;
import net.minecraft.client.renderer.LevelRenderer;
import net.coderbot.iris.shaderpack.OptionalBoolean;
import net.coderbot.iris.shaderpack.PackDirectives;
import net.coderbot.iris.shaderpack.PackShadowDirectives;
import net.coderbot.iris.shaderpack.ProgramSource;
import net.coderbot.iris.shadow.ShadowMatrices;
import net.coderbot.iris.shadows.CullingDataCache;
import net.coderbot.iris.shadows.Matrix4fAccess;
import net.coderbot.iris.shadows.ShadowCompositeRenderer;
import net.coderbot.iris.shadows.ShadowRenderTargets;
import net.coderbot.iris.shadows.frustum.BoxCuller;
import net.coderbot.iris.shadows.frustum.CullEverythingFrustum;
import net.coderbot.iris.shadows.frustum.FrustumHolder;
import net.coderbot.iris.shadows.frustum.advanced.AdvancedShadowCullingFrustum;
import net.coderbot.iris.shadows.frustum.fallback.BoxCullingFrustum;
import net.coderbot.iris.shadows.frustum.fallback.NonCullingFrustum;
import net.coderbot.iris.uniforms.CameraUniforms;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.coderbot.iris.uniforms.CelestialUniforms;
import net.coderbot.iris.vendored.joml.Vector3d;
import net.coderbot.iris.vendored.joml.Vector4f;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.tileentity.TileEntity;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.ARBTextureSwizzle;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public class ShadowRenderer {
    public static Matrix4f MODELVIEW;
    public static Matrix4f PROJECTION;
    public static List<TileEntity> visibleBlockEntities;
    public static boolean ACTIVE = false;

    /**
     * Scratch buffer for loading {@link #MODELVIEW} onto the GL model-view stack in
     * {@link #setupGlState(float[])}. Client render thread only, reused every pass.
     */
    private static final FloatBuffer MODELVIEW_BUFFER = BufferUtils.createFloatBuffer(16);

    private final float halfPlaneLength;
    private final float renderDistanceMultiplier;
    private final float entityShadowDistanceMultiplier;
    private final int resolution;
    private final float intervalSize;
    private final Float fov;
    private final ShadowRenderTargets targets;
    /** Shadow composite programs, run after the shadow map is complete. Never null. */
    private final ShadowCompositeRenderer compositeRenderer;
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
    private boolean savedRenderChunksMany = true;
    private boolean renderChunksManySaved = false;
    private FrustumHolder terrainFrustumHolder;
    private FrustumHolder entityFrustumHolder;
    private String debugStringTerrain = "(unavailable)";
    // Number of terrain layers the shadow pass actually submitted this frame. Upstream Iris reports
    // LevelRenderer section statistics here; 1.12.2's LevelRenderer stub has no equivalent counter
    // (renderChunkLayer returns void), so the honest substitute is the layer count, which also
    // answers "is the shadow terrain pass running at all".
    private int terrainLayersDrawn = 0;
    private int renderedShadowEntities = 0;
    private int renderedShadowBlockEntities = 0;
    private Profiler profiler;

    public ShadowRenderer(ProgramSource shadow, PackDirectives directives,
                          ShadowRenderTargets shadowRenderTargets, ShadowCompositeRenderer compositeRenderer) {

        this.profiler = Minecraft.getMinecraft().profiler;
        this.compositeRenderer = compositeRenderer;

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

    private static float getShadowAngle() {
        // 2026-10-21: this used to compute getWorldTime() / 24000.0F directly and then add
        // the 0.25 sunrise offset in getSunAngle(). The 1.12.2 celestial angle is
        // rawTime / 24000 - 0.25 (WorldProvider.calculateCelestialAngle), and the pack
        // receives CelestialUniforms.getShadowAngle(), i.e. the angle WITH that -0.25.
        // The duplicated computation was therefore a full quarter day (90 degrees) ahead
        // of the sun the pack draws, which is why the shadows never matched the sun and
        // why the sun/moon branch disagreed at night. Use the same value the uniform uses.
        return CelestialUniforms.getShadowAngle();
    }

    public void setUsesImages(boolean usesImages) {
        this.packHasVoxelization = packHasVoxelization || usesImages;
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
        if (packCullingState != OptionalBoolean.TRUE) {
            double distance = halfPlaneLength * renderMultiplier;

            String reason;

            if (packCullingState == OptionalBoolean.FALSE) {
                reason = "(set by shader pack)";
            } else if (packHasVoxelization) {
                reason = "(voxelization detected)";
            } else {
                // 2026-11-12: distance-only for packs that do not explicitly request advanced
                // culling. In-client, with Mellow's DYNAMIC_SHADOWS the shadow map contents
                // changed when the player only rotated the camera, while [SHADOWMAP] proved the
                // map, its depth range and the uniform matrices correct. The only view-dependent
                // input left is AdvancedShadowCullingFrustum, which is built from the camera's
                // gbuffer frustum. Distance-only renders every caster within the shadow distance
                // and cannot depend on the view direction. Modern Oculus defaults to advanced
                // culling, so this is a port fallback, not parity; restore the DEFAULT branch
                // once the frustum matches the reference.
                reason = "(advanced culling disabled in port)";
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
                }

                boxCuller = new BoxCuller(distance);
            }

            cullingInfo = "Advanced Frustum Culling enabled";

            Vector4f shadowLightPosition = new CelestialUniforms(sunPathRotation).getShadowLightPositionInWorldSpace();

            net.coderbot.iris.vendored.joml.Vector3f shadowLightVectorFromOrigin =
                    new net.coderbot.iris.vendored.joml.Vector3f(shadowLightPosition.x(), shadowLightPosition.y(), shadowLightPosition.z());

            shadowLightVectorFromOrigin.normalize();

            return holder.setInfo(new AdvancedShadowCullingFrustum(((Matrix4fAccess) (Object) CapturedRenderingState.INSTANCE.getGbufferModelView()).convertToJOML(),
                    ((Matrix4fAccess) (Object) CapturedRenderingState.INSTANCE.getGbufferProjection()).convertToJOML(), shadowLightVectorFromOrigin, boxCuller), distanceInfo, cullingInfo);

        }

        return holder;
    }

    private void setupGlState(float[] projMatrix) {
        // Set up our projection matrix and load it into the legacy matrix stack
        IrisRenderSystem.setupProjectionMatrix(projMatrix);

        // 1.12.2 port: 1.12.2 has no per-draw MatrixStack — entities and block entities are drawn
        // through the fixed-function stack, and the pack's vanilla-form shadow program still reads
        // ftransform(). The shadow model-view must therefore sit on the GL model-view stack for the
        // whole pass. The fork loads it ABSOLUTELY (pushMatrix + loadMatrix, net.oculus
        // ShadowRenderer.setupGlState); 1.16.5 only loads the projection here because there the
        // model-view reaches the draw through poseStack arguments.
        MODELVIEW_BUFFER.clear();
        MODELVIEW.store(MODELVIEW_BUFFER);
        // rewind(), NOT flip(): the vendored joml writes ABSOLUTE at buffer.position() and never
        // advances it (MemUtil.put(this, buffer.position(), buffer)), so position is still 0 after
        // store() — flip() would set limit = position = 0 and glMultMatrix would reject the empty
        // buffer ("Number of remaining buffer elements is 0"). Same trap and same fix as the
        // 2026-10-10 [UNIFORM RB] bug in IrisChunkProgram.uniformMatrix.
        MODELVIEW_BUFFER.rewind();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        // Load the shadow model-view ABSOLUTELY (loadIdentity + multMatrix == the fork's
        // loadMatrix(MODELVIEW)). This hook runs after EntityRenderer.setupCameraTransform
        // (MixinLevelRenderer.iris$renderTerrainShadows), so the model-view stack top here is the
        // main camera view matrix. Multiplying S on top of it would leave camera * S: entities and
        // block entities would be placed into the shadow map relative to the current view, and
        // their shadows would swing whenever the camera rotates. The camera matrix must be
        // replaced, not multiplied with. (Found 2026-10-17 while triaging the user report
        // "shadows change because of my camera rotation"; the copy in this tree only added
        // multMatrix after pushMatrix.)
        GlStateManager.loadIdentity();
        GlStateManager.multMatrix(MODELVIEW_BUFFER);

        // Disable backface culling
        // This partially works around an issue where if the front face of a mountain isn't visible, it casts no
        // shadow.
        //
        // However, it only partially resolves issues of light leaking into caves.
        //
        // TODO: Better way of preventing light from leaking into places where it shouldn't
        GlStateManager.disableCull();
    }

    // TEMPORARY PROBE 2026-11-11 [SHADOWX] rate limiter: one line per 5 s, global (not per
    // program, not per pass) per the instrumentation rule in AGENTS.md.
    private static long lastShadowAnchorLog = 0L;

    private void shadowAnchorProbe(double cameraX, double cameraY, double cameraZ) {
        long now = System.currentTimeMillis();

        if (now - lastShadowAnchorLog < 5000L) {
            return;
        }

        lastShadowAnchorLog = now;

        if (MODELVIEW == null || PROJECTION == null) {
            Iris.logger.info("[SHADOWX] matrices missing: MODELVIEW={} PROJECTION={}", MODELVIEW, PROJECTION);
            return;
        }

        float[] mv = ((Matrix4fAccess) (Object) MODELVIEW).copyIntoArray();
        float[] pj = ((Matrix4fAccess) (Object) PROJECTION).copyIntoArray();

        // Camera-relative origin is what the shadow model view is built around: the chunk
        // geometry arrives camera-relative, so (0,0,0) is the player's eye in that space.
        float[] atCamera = projectToShadowMap(pj, mv, 0.0F, 0.0F, 0.0F);
        float[] atFeet = projectToShadowMap(pj, mv, 0.0F, -1.62F, 0.0F);

        FloatBuffer glBuffer = BufferUtils.createFloatBuffer(16);
        float[] glMv = new float[16];
        float[] glPj = new float[16];

        GlStateManager.getFloat(GL11.GL_MODELVIEW_MATRIX, glBuffer);
        for (int i = 0; i < 16; i++) {
            glMv[i] = glBuffer.get(i);
        }

        GlStateManager.getFloat(GL11.GL_PROJECTION_MATRIX, glBuffer);
        for (int i = 0; i < 16; i++) {
            glPj[i] = glBuffer.get(i);
        }

        Iris.logger.info("[SHADOWX] hpl={} res={} int={} sun={} ang={} cam=({}, {}, {})"
                        + " uvCam=({}, {}, {}) uvFeet=({}, {}, {})"
                        + " mv3=({}, {}, {}) glMv3=({}, {}, {})"
                        + " pj=({}, {}, {}, {}) glPj=({}, {}, {}, {})",
                halfPlaneLength, resolution, intervalSize, sunPathRotation, getShadowAngle(),
                cameraX, cameraY, cameraZ,
                atCamera[0], atCamera[1], atCamera[2],
                atFeet[0], atFeet[1], atFeet[2],
                mv[12], mv[13], mv[14],
                glMv[12], glMv[13], glMv[14],
                pj[0], pj[5], pj[10], pj[14],
                glPj[0], glPj[5], glPj[10], glPj[14]);
    }

    /**
     * Projects a camera-relative point through the shadow transform and returns
     * (u, v, depth) in shadow-map space. Column-major throughout, like OpenGL.
     */
    private static float[] projectToShadowMap(float[] pj, float[] mv, float x, float y, float z) {
        float vx = mv[0] * x + mv[4] * y + mv[8] * z + mv[12];
        float vy = mv[1] * x + mv[5] * y + mv[9] * z + mv[13];
        float vz = mv[2] * x + mv[6] * y + mv[10] * z + mv[14];
        float vw = mv[3] * x + mv[7] * y + mv[11] * z + mv[15];

        float cx = pj[0] * vx + pj[4] * vy + pj[8] * vz + pj[12] * vw;
        float cy = pj[1] * vx + pj[5] * vy + pj[9] * vz + pj[13] * vw;
        float cz = pj[2] * vx + pj[6] * vy + pj[10] * vz + pj[14] * vw;
        float cw = pj[3] * vx + pj[7] * vy + pj[11] * vz + pj[15] * vw;

        if (Math.abs(cw) < 1.0E-6F) {
            return new float[]{Float.NaN, Float.NaN, Float.NaN};
        }

        return new float[]{cx / cw * 0.5F + 0.5F, cy / cw * 0.5F + 0.5F, cz / cw * 0.5F + 0.5F};
    }

    // TEMPORARY PROBE 2026-11-12 [SHADOWMAP] (remove with the other shadow probes; cleanup entry
    // in docs/agent-handoff.md). User report: Mellow `DYNAMIC_SHADOWS` — the dynamic shadow path
    // changes with camera rotation. [SHADOWX] already proved the matrices and the uniforms are
    // camera-independent, so the remaining unknown is the map itself: whether terrain reaches it,
    // and whether its depth values sit where Mellow's `distort()` (z * 0.2) expects them.
    //
    // Reads the whole depth attachment once per 5 s (single global timer) and reports classes of
    // values rather than one pixel, so a single bad readback cannot fake the result.
    // Kill criteria:
    //   occluded < 1%             -> terrain never reaches the map (culling / rasterisation bug)
    //   min < 0.4 or max > 0.6    -> depth range disagrees with the pack's distort(z * 0.2)
    //   occluded high and in range -> the map is fine; look at sampling/uniforms instead
    private static long iris$lastShadowMapLog;

    private void shadowMapProbe() {
        long now = System.currentTimeMillis();

        if (now - iris$lastShadowMapLog < 5000L) {
            return;
        }

        iris$lastShadowMapLog = now;

        int drawBinding = GlStateManager.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int readBinding = GlStateManager.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        GlFramebuffer fb = null;

        try {
            fb = new GlFramebuffer();
            fb.addDepthAttachment(targets.getDepthTexture().getTextureId());
            fb.noDrawBuffers();
            fb.bindAsReadBuffer();
            boolean complete = fb.isComplete();

            float[] pixels = new float[resolution * resolution];
            IrisRenderSystem.readPixels(0, 0, resolution, resolution, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, pixels);
            int err = GlStateManager.glGetError();

            int occluded = 0;
            int abovePointSix = 0;
            int belowPointFour = 0;
            float min = 1.0F;
            float max = 0.0F;
            double sum = 0.0;

            for (float depth : pixels) {
                if (depth < 0.999F) {
                    occluded++;
                    sum += depth;

                    if (depth < min) {
                        min = depth;
                    }

                    if (depth > max) {
                        max = depth;
                    }

                    if (depth > 0.6F) {
                        abovePointSix++;
                    }

                    if (depth < 0.4F) {
                        belowPointFour++;
                    }
                }
            }

            Iris.logger.info("[SHADOWMAP] res={} complete={} occluded={}/{} ({}%) min={} max={} mean={} above06={} below04={} glErr={}",
                    resolution, complete, occluded, pixels.length, (100.0 * occluded / pixels.length),
                    min, max, occluded == 0 ? -1.0 : sum / occluded, abovePointSix, belowPointFour, err);
        } catch (Exception e) {
            Iris.logger.error("[SHADOWMAP] readback failed", e);
        } finally {
            // Restore the bindings before deleting the readback FBO; see debugReadbackAt in
            // DeferredWorldRenderingPipeline for why deleting while bound corrupts the pipeline.
            OpenGlHelper.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawBinding);
            OpenGlHelper.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readBinding);

            if (fb != null) {
                fb.destroy();
            }
        }
    }

    private void restoreGlState() {
        // Restore the shadow-pass override of Minecraft.renderChunksMany (see renderShadows).
        if (renderChunksManySaved) {
            Minecraft.getMinecraft().renderChunksMany = savedRenderChunksMany;
            renderChunksManySaved = false;
        }

        // Restore backface culling
        GlStateManager.enableCull();

        // Pop the shadow model-view pushed in setupGlState()
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.popMatrix();

        // Make sure to unload the projection matrix
        IrisRenderSystem.restoreProjectionMatrix();
    }

    private void copyPreTranslucentDepth() {
        profiler.startSection("translucent depth copy");

        targets.copyPreTranslucentDepth();
    }

    private void renderEntities(LevelRenderer levelRenderer, Frustum frustum, MultiBufferSource.BufferSource bufferSource, PoseStack modelView, double cameraX, double cameraY, double cameraZ, float tickDelta) {
        // 67dee97d Cluster-A-leak fix (restored 2026-09-27, R4): vanilla entity
        // rendering binds textures assuming the active unit is 0 (mc-source: none
        // of those paths call setActiveTexture first). The shadow pass inherits
        // whatever unit the main pass left behind, so reset it here before the
        // shadow entity loop. Dropped from the tree before the b2e622b73 snapshot.
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);

        RenderManager dispatcher = levelRenderer.getEntityRenderDispatcher();

        int shadowEntities = 0;

        profiler.startSection("cull");

        List<Entity> renderedEntities = new ArrayList<>(32);

        // TODO: I'm sure that this can be improved / optimized.
        for (Entity entity : getLevel().loadedEntityList) {
            if (!dispatcher.shouldRender(entity, frustum, cameraX, cameraY, cameraZ) || (entity instanceof net.minecraft.entity.player.EntityPlayerMP && ((net.minecraft.entity.player.EntityPlayerMP) entity).isSpectator())) {
                continue;
            }

            renderedEntities.add(entity);
        }

        profiler.startSection("sort");

        // Sort the entities by type first in order to allow vanilla's entity batching system to work better.
        renderedEntities.sort(Comparator.comparingInt(entity -> EntityList.getID(entity.getClass())));

        profiler.startSection("build geometry");

        for (Entity entity : renderedEntities) {
            levelRenderer.renderEntity(entity, cameraX, cameraY, cameraZ, tickDelta, modelView, bufferSource);
            shadowEntities++;
        }

        renderedShadowEntities = shadowEntities;

        profiler.endSection();
    }

    private void renderPlayerEntity(LevelRenderer levelRenderer, Frustum frustum, MultiBufferSource.BufferSource bufferSource, PoseStack modelView, double cameraX, double cameraY, double cameraZ, float tickDelta) {
        RenderManager dispatcher = levelRenderer.getEntityRenderDispatcher();

        profiler.startSection("cull");

        Entity player = Minecraft.getMinecraft().player;

        if (!dispatcher.shouldRender(player, frustum, cameraX, cameraY, cameraZ) || (player instanceof net.minecraft.entity.player.EntityPlayerMP && ((net.minecraft.entity.player.EntityPlayerMP) player).isSpectator())) {
            return;
        }

        profiler.startSection("build geometry");

        int shadowEntities = 0;

        if (!player.getPassengers().isEmpty()) {
            for (int i = 0; i < player.getPassengers().size(); i++) {
                levelRenderer.renderEntity(player.getPassengers().get(i), cameraX, cameraY, cameraZ, tickDelta, modelView, bufferSource);
                shadowEntities++;
            }
        }

        if (player.getRidingEntity() != null) {
            levelRenderer.renderEntity(player.getRidingEntity(), cameraX, cameraY, cameraZ, tickDelta, modelView, bufferSource);
            shadowEntities++;
        }

        levelRenderer.renderEntity(player, cameraX, cameraY, cameraZ, tickDelta, modelView, bufferSource);

        shadowEntities++;

        renderedShadowEntities = shadowEntities;

        profiler.endSection();
    }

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

    public void renderShadows(LevelRenderer levelRenderer, ActiveRenderInfo playerCamera) {
        if (IrisVideoSettings.getOverriddenShadowDistance(IrisVideoSettings.shadowDistance) == 0) {
            return;
        }

        // We have to re-query this each frame since this changes based on whether the profiler is active
        // If the profiler is inactive, it will return InactiveProfiler.INSTANCE
        this.profiler = Minecraft.getMinecraft().profiler;

        Minecraft client = Minecraft.getMinecraft();

        profiler.startSection("shadows");
        ACTIVE = true;

        // TEMPORARY probe: brackets the shadow pass so the frame's GL error can be attributed.
        GlErrorProbe.check("pre-shadow");
        terrainLayersDrawn = 0;

        // NB: We store the previous player buffers in order to be able to allow mods rendering entities in the shadow pass (Flywheel) to use the shadow buffers instead.
        RenderBuffers playerBuffers = levelRenderer.getRenderBuffers();
        levelRenderer.setRenderBuffers(buffers);

        visibleBlockEntities = new ArrayList<>();

        // Create our camera
        PoseStack modelView = createShadowModelView(this.sunPathRotation, this.intervalSize);
        MODELVIEW = modelView.last().pose().copy();
        float[] projMatrix;
        if (this.fov != null) {
            // If FOV is not null, the pack wants a perspective based projection matrix. (This is to support legacy packs)
            projMatrix = ShadowMatrices.createPerspectiveMatrix(this.fov);
        } else {
            projMatrix = ShadowMatrices.createOrthoMatrix(halfPlaneLength);
        }

        PROJECTION = new Matrix4f();
        ((Matrix4fAccess) (Object) PROJECTION).copyFromArray(projMatrix);

        profiler.startSection("terrain_setup");

        if (levelRenderer instanceof CullingDataCache) {
            ((CullingDataCache) levelRenderer).saveState();
        }

        profiler.startSection("initialize frustum");

        terrainFrustumHolder = createShadowFrustum(renderDistanceMultiplier, terrainFrustumHolder);

        // Determine the player camera position
        Vector3d cameraPos = CameraUniforms.getUnshiftedCameraPosition();

        double cameraX = cameraPos.x();
        double cameraY = cameraPos.y();
        double cameraZ = cameraPos.z();

        // Center the frustum on the player camera position
        terrainFrustumHolder.getFrustum().setPosition(cameraX, cameraY, cameraZ);

        profiler.endSection();

        // Disable chunk occlusion culling - it's a bit complex to get this properly working with shadow rendering
        // as-is, however in the future it will be good to work on restoring it for a nice performance boost.
        //
        // TODO: Get chunk occlusion working with shadows
        //
        // 1.12.2 equivalent of modern Oculus' `client.smartCull = false` for the shadow pass.
        // With renderChunksMany on, vanilla's terrain BFS refuses to step back into the direction
        // it came from and will not cross faces marked non-visible, so chunks behind the camera
        // never reach the shadow map and the map depends on where the player looks. Modern resets
        // smartCull around the pass (`ShadowRenderer.java:412-413`); the fork does the same with
        // this exact field. Restored in restoreGlState().
        this.savedRenderChunksMany = client.renderChunksMany;
        this.renderChunksManySaved = true;
        client.renderChunksMany = false;

        // Always schedule a terrain update
        // TODO: Only schedule a terrain update if the sun / moon is moving, or the shadow map camera moved.
        // We have to ensure that we don't regenerate clouds every frame, since that's what needsUpdate ends up doing.
        // This took up to 10% of the frame time before we applied this fix! That's really bad!
        boolean regenerateClouds = levelRenderer.shouldRegenerateClouds();
        levelRenderer.setShouldRegenerateClouds(regenerateClouds);

        // Execute the vanilla terrain setup / culling routines using our shadow frustum.
        //
        // 2026-10-21: the frame index must be disjoint from the one the main pass uses.
        // Relictium's ChunkGraphCuller marks every visited node with lastVisibleFrame = frame and
        // bfsEnqueue treats node.getLastVisibleFrame() == activeFrame as "already enqueued"
        // (ChunkGraphNode:37-43, ChunkGraphCuller:131-139). Vanilla passes
        // EntityRenderer.frameCount++ (0,1,2,...) to setupTerrain, and this stub's frameId also
        // starts at 0 and advances once per pass, so both passes used the SAME number every frame.
        // The main pass then skipped every node the shadow pass had just visited and kept only the
        // root chunk: C: 1/17424, only the chunk under the player visible. Keep the shadow index in
        // a high, disjoint range; it is only compared for equality (and for
        // hasForcedFrustum = frame == renderDistanceChunks in Relictium).
        int shadowFrame = levelRenderer.getFrameId() | 0x40000000;
        levelRenderer.setupRender(playerCamera, terrainFrustumHolder.getFrustum(), false, shadowFrame, false);

        // Don't forget to increment the frame counter! This variable is arbitrary and only used in terrain setup,
        // and if it's not incremented, the vanilla culling code will get confused and think that it's already seen
        // chunks during traversal, and break rendering in concerning ways.
        levelRenderer.setFrameId(levelRenderer.getFrameId() + 1);

        // smartCull not available in 1.12.2

        profiler.startSection("terrain");

        setupGlState(projMatrix);

        // TEMPORARY PROBE 2026-11-11 [SHADOWX] (remove with the other shadow probes; cleanup
        // entry in docs/agent-handoff.md).
        // User report: "shadow projection not stuck to the player" in Sildur's / Mellow /
        // Photon, correct in Complementary / Solas. The matrix maths matches 1.16.5 (the
        // self-test vectors in ShadowMatrices are 1.16.5's own), so this measures the two
        // things that are still unverified:
        //   uvCam  - the camera origin projected through P * S. If the shadow view follows the
        //            player this stays at ~0.5,0.5 across lines while walking; if the map is
        //            world-anchored rather than camera-anchored it drifts with X/Z.
        //   glMv3 / glPj - the matrices actually loaded into GL, against the matrices the
        //            shader uniforms are built from. A mismatch here means the map is
        //            rasterised with one view and sampled with another.
        // One line per 5 s, single global timer.
        shadowAnchorProbe(cameraX, cameraY, cameraZ);

        // Render all opaque terrain unless pack requests not to
        if (shouldRenderTerrain) {
            levelRenderer.renderChunkLayer(RenderType.solid(), modelView, cameraX, cameraY, cameraZ);
            levelRenderer.renderChunkLayer(RenderType.cutout(), modelView, cameraX, cameraY, cameraZ);
            levelRenderer.renderChunkLayer(RenderType.cutoutMipped(), modelView, cameraX, cameraY, cameraZ);
            terrainLayersDrawn += 3;
        }

        profiler.startSection("entities");

        // Get the current tick delta. Normally this is the same as client.getTickDelta(), but when the game is paused,
        // it is set to a fixed value.
        final float tickDelta = CapturedRenderingState.INSTANCE.getTickDelta();

        // Create a constrained shadow frustum for entities to avoid rendering faraway entities in the shadow pass,
        // if the shader pack has requested it. Otherwise, use the same frustum as for terrain.
        boolean hasEntityFrustum = false;

        if (entityShadowDistanceMultiplier == 1.0F || entityShadowDistanceMultiplier < 0.0F) {
            entityFrustumHolder.setInfo(terrainFrustumHolder.getFrustum(), terrainFrustumHolder.getDistanceInfo(), terrainFrustumHolder.getCullingInfo());
        } else {
            hasEntityFrustum = true;
            entityFrustumHolder = createShadowFrustum(renderDistanceMultiplier * entityShadowDistanceMultiplier, entityFrustumHolder);
        }

        Frustum entityShadowFrustum = entityFrustumHolder.getFrustum();
        entityShadowFrustum.setPosition(cameraX, cameraY, cameraZ);

        // Render nearby entities
        //
        // Note: We must use a separate BuilderBufferStorage object here, or else very weird things will happen during
        // rendering.
        if (renderBuffersExt != null) {
            renderBuffersExt.beginLevelRendering();
        }

        if (buffers instanceof DrawCallTrackingRenderBuffers) {
            ((DrawCallTrackingRenderBuffers) buffers).resetDrawCounts();
        }

        MultiBufferSource.BufferSource bufferSource = buffers.bufferSource();

        // Publish per-entity filtering flags for the shadow pass (restored
        // 2026-09-27, R2): the top-level MixinRenderManager and
        // MixinTileEntityRendererDispatcher read these to skip entities that
        // the shader pack doesn't want in the shadow map. Without this call
        // the flags stay at their defaults and pack culling is ignored.
        net.coderbot.iris.shadows.ShadowRenderingState.beginEntityFiltering(
                shouldRenderEntities, shouldRenderPlayer, shouldRenderBlockEntities);

        if (shouldRenderEntities) {
            renderEntities(levelRenderer, entityShadowFrustum, bufferSource, modelView, cameraX, cameraY, cameraZ, tickDelta);
        } else if (shouldRenderPlayer) {
            renderPlayerEntity(levelRenderer, entityShadowFrustum, bufferSource, modelView, cameraX, cameraY, cameraZ, tickDelta);
        }

        if (shouldRenderBlockEntities) {
            renderBlockEntities(bufferSource, modelView, cameraX, cameraY, cameraZ, tickDelta, hasEntityFrustum);
        }

        // Reset filtering flags (good hygiene; areShadowsCurrentlyBeingRendered()
        // is false by this point so the mixin gates wouldn't fire, but keep state
        // clean — statics outlive the pipeline, see R1).
        net.coderbot.iris.shadows.ShadowRenderingState.beginEntityFiltering(true, true, true);

        profiler.startSection("draw entities");

        // NB: Don't try to draw the translucent parts of entities afterwards. It'll cause problems since some
        // shader packs assume that everything drawn afterwards is actually translucent and should cast a colored
        // shadow...
        bufferSource.endBatch();

        copyPreTranslucentDepth();

        profiler.startSection("translucent terrain");

        // TODO: Prevent these calls from scheduling translucent sorting...
        // It doesn't matter a ton, since this just means that they won't be sorted in the normal rendering pass.
        // Just something to watch out for, however...
        if (shouldRenderTranslucent) {
            levelRenderer.renderChunkLayer(RenderType.translucent(), modelView, cameraX, cameraY, cameraZ);
            terrainLayersDrawn += 1;
        }

        // TEMPORARY PROBE 2026-11-12 [SHADOWMAP]: see shadowMapProbe().
        shadowMapProbe();

        // Note: Apparently tripwire isn't rendered in the shadow pass.
        // worldRenderer.invokeRenderType(RenderType.getTripwire(), modelView, cameraX, cameraY, cameraZ);

        if (renderBuffersExt != null) {
            renderBuffersExt.endLevelRendering();
        }

        debugStringTerrain = terrainLayersDrawn + " chunk layers";

        profiler.startSection("generate mipmaps");

        generateMipmaps();

        profiler.startSection("restore gl state");

        restoreGlState();

        if (levelRenderer instanceof CullingDataCache) {
            ((CullingDataCache) levelRenderer).restoreState();
        }

        // Shadow composite programs run once the shadow map is complete and before the main pass
        // samples it. Modern Oculus calls this at the same point: after GL state restore and the
        // main framebuffer bind, before the player render buffers are restored.
        compositeRenderer.renderAll();

        levelRenderer.setRenderBuffers(playerBuffers);

        GlErrorProbe.check("post-shadow");

        ACTIVE = false;
        profiler.endSection();
        profiler.startSection("updatechunks");
    }

    public void destroy() {
        compositeRenderer.destroy();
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
}
