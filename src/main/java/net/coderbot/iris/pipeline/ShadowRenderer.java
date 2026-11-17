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
import net.coderbot.iris.shaderpack.PackDirectives;
import net.coderbot.iris.shaderpack.PackShadowDirectives;
import net.coderbot.iris.shaderpack.ProgramSource;
import net.coderbot.iris.shaderpack.ShadowCullState;
import net.coderbot.iris.shadow.ShadowMatrices;
import net.coderbot.iris.shadows.CullingDataCache;
import net.coderbot.iris.shadows.Matrix4fAccess;
import net.coderbot.iris.shadows.ShadowCompositeRenderer;
import net.coderbot.iris.shadows.ShadowRenderTargets;
import net.coderbot.iris.shadows.frustum.BoxCuller;
import net.coderbot.iris.shadows.frustum.CullEverythingFrustum;
import net.coderbot.iris.shadows.frustum.FrustumHolder;
import net.coderbot.iris.shadows.frustum.advanced.AdvancedShadowCullingFrustum;
import net.coderbot.iris.shadows.frustum.advanced.ReversedAdvancedShadowCullingFrustum;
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
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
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
    private final float nearPlane;
    private final float farPlane;
    private final float renderDistanceMultiplier;
    private final float entityShadowDistanceMultiplier;
    private final int resolution;
    private final float intervalSize;
    private final Float fov;
    private final ShadowRenderTargets targets;
    /** Shadow composite programs, run after the shadow map is complete. Never null. */
    private final ShadowCompositeRenderer compositeRenderer;
    private final ShadowCullState packCullingState;
    private final float voxelDistance;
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
        this.nearPlane = shadowDirectives.getNearPlane();
        this.farPlane = shadowDirectives.getFarPlane();
        this.voxelDistance = shadowDirectives.getVoxelDistance();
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
            this.packCullingState = ShadowCullState.DEFAULT;
        }

        // Permanent diagnostic, one line per shadow pipeline. Distinguishes "the pack asked for
        // reversed" from "the parser rejected the value and we fell back", which is the whole
        // difference C-01 is about; without it the only trace of the choice is F3.
        Iris.logger.info("[SHADOWCULL] state={} voxel={} distanceRenderMul={} voxelDistance={}",
                packCullingState, packHasVoxelization, renderDistanceMultiplier, voxelDistance);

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

        // TEMPORARY PROBE 2026-11-13 [SHADOWGL]: see the field comment.
        shadowGlProbe("configure");

        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
    }

    // TEMPORARY PROBE 2026-11-13 [SHADOWGL]: one global 5 s window, matching the other probes.
    private void shadowGlProbe(String where) {
        long now = System.currentTimeMillis();

        if (now - iris$lastShadowGlLog < 5000L) {
            return;
        }

        iris$lastShadowGlLog = now;

        logDepthSamplerState(where, "tex0", targets.getDepthTexture().getTextureId(), targets.isHardwareFiltered(0));
        logDepthSamplerState(where, "tex1", targets.getDepthTextureNoTranslucents().getTextureId(), targets.isHardwareFiltered(1));
    }

    private void logDepthSamplerState(String where, String name, int texture, boolean hardwareFiltered) {
        Iris.logger.info("[SHADOWGL] {} {} id={} hwf={} cmpMode={} cmpFunc={} min={} mag={}",
                where, name, texture, hardwareFiltered,
                IrisRenderSystem.getTexParameteri(texture, GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE),
                IrisRenderSystem.getTexParameteri(texture, GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_FUNC),
                IrisRenderSystem.getTexParameteri(texture, GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER),
                IrisRenderSystem.getTexParameteri(texture, GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER));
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

        // 2026-11-16: four-state `shadow.culling`, ported from modern Oculus'
        // ShadowRenderer.createShadowFrustum. The port used to treat this as a boolean, reject
        // `reversed`, and fall back to the distance-only box for every pack that asked for it -
        // which is nine of the packs in Shaders_examples, BSL and Complementary among them.
        // Distance-only is correct for ShadowCullState.DISTANCE (`shadow.culling = false`) and for
        // voxelizing packs that did not say anything (DEFAULT); everything else gets the
        // light-oriented frustum, and REVERSED gets the variant that also keeps near geometry.
        if ((packCullingState == ShadowCullState.DEFAULT && packHasVoxelization)
                || packCullingState == ShadowCullState.DISTANCE) {
            double distance = halfPlaneLength * renderMultiplier;

            String reason;

            if (packCullingState == ShadowCullState.DISTANCE) {
                reason = "(set by shader pack)";
            } else {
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

            boolean isReversed = packCullingState == ShadowCullState.REVERSED;

            // Assume render multiplier is meant to be 1 if reversed culling is on.
            if (isReversed && renderMultiplier < 0) {
                renderMultiplier = 1.0f;
            }

            double distance = (isReversed ? voxelDistance : halfPlaneLength) * renderMultiplier;
            String setter = "(set by shader pack)";

            if (renderMultiplier < 0) {
                distance = IrisVideoSettings.shadowDistance * 16;
                setter = "(set by user)";
            }

            if (distance >= Minecraft.getMinecraft().gameSettings.renderDistanceChunks * 16 && !isReversed) {
                distanceInfo = Minecraft.getMinecraft().gameSettings.renderDistanceChunks * 16
                        + " blocks (capped by normal render distance)";
                boxCuller = null;
            } else {
                distanceInfo = distance + " blocks " + setter;

                if (distance == 0.0 && !isReversed) {
                    cullingInfo = "no shadows rendered";
                    holder.setInfo(new CullEverythingFrustum(), distanceInfo, cullingInfo);
                }

                boxCuller = new BoxCuller(distance);
            }

            cullingInfo = (isReversed ? "Reversed" : "Advanced") + " Frustum Culling enabled";

            Vector4f shadowLightPosition = new CelestialUniforms(sunPathRotation).getShadowLightPositionInWorldSpace();

            net.coderbot.iris.vendored.joml.Vector3f shadowLightVectorFromOrigin =
                    new net.coderbot.iris.vendored.joml.Vector3f(shadowLightPosition.x(), shadowLightPosition.y(), shadowLightPosition.z());

            shadowLightVectorFromOrigin.normalize();

            if (isReversed) {
                return holder.setInfo(new ReversedAdvancedShadowCullingFrustum(
                                ((Matrix4fAccess) (Object) CapturedRenderingState.INSTANCE.getGbufferModelView()).convertToJOML(),
                                ((Matrix4fAccess) (Object) CapturedRenderingState.INSTANCE.getGbufferProjection()).convertToJOML(),
                                shadowLightVectorFromOrigin, boxCuller, new BoxCuller(halfPlaneLength * renderMultiplier)),
                        distanceInfo, cullingInfo);
            }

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

        // TEMPORARY PROBE 2026-11-13 [SHADOWDIR] (remove with the other shadow probes; cleanup
        // entry in docs/agent-handoff.md). User report: terrain shadows are rotated by roughly 90
        // degrees and stretched, while entity shadows are correct. The map and the shader uniforms
        // are built from the same matrix, so the next thing to measure is the light axis itself:
        // the shadow camera must look from the sun toward the scene, i.e.
        // dot(sunDirection, camForward) must be -1. A value near 0 is the reported 90 degrees; a
        // positive value means the camera sits on the wrong side of the player.
        {
            net.coderbot.iris.vendored.joml.Matrix4f inverse =
                    ((Matrix4fAccess) (Object) MODELVIEW).convertToJOML()
                            .invert(new net.coderbot.iris.vendored.joml.Matrix4f());
            net.coderbot.iris.vendored.joml.Vector4f forward =
                    inverse.transform(new net.coderbot.iris.vendored.joml.Vector4f(0.0F, 0.0F, -1.0F, 0.0F));
            net.coderbot.iris.vendored.joml.Vector4f sun =
                    new CelestialUniforms(sunPathRotation).getShadowLightPositionInWorldSpace();

            double sunLength = Math.sqrt(sun.x * sun.x + sun.y * sun.y + sun.z * sun.z);
            double forwardLength = Math.sqrt(forward.x * forward.x + forward.y * forward.y + forward.z * forward.z);

            if (sunLength > 1.0E-6D && forwardLength > 1.0E-6D) {
                double dot = (sun.x * forward.x + sun.y * forward.y + sun.z * forward.z) / (sunLength * forwardLength);

                Iris.logger.info("[SHADOWDIR] sun=({}, {}, {}) camForward=({}, {}, {}) dot={}",
                        sun.x / sunLength, sun.y / sunLength, sun.z / sunLength,
                        forward.x / forwardLength, forward.y / forwardLength, forward.z / forwardLength,
                        dot);
            }
        }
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

    // TEMPORARY PROBE 2026-11-16 [SHADOWBAND] (remove with the other shadow probes; cleanup entry in
    // docs/agent-handoff.md). Sildur's writes 8-11 % of the map outside the depth band its own shadow
    // vertex shader can possibly produce (shadow.vsh:23 `position.z /= 6.0` => 0.4167..0.5833), while
    // every other pack stays inside its band to within 0.9 %. Two readbacks in the same 5 s window -
    // one right after the opaque terrain layers, one after entities/translucent - say which draw
    // introduces the strays. Kill: if the terrain readback already holds them, the shadow program
    // itself is inconsistent between draws; if they appear only in the final readback, the vanilla
    // entity/block-entity path is writing uncompressed depth into the map.
    private static boolean iris$shadowBandPairPending;

    // TEMPORARY PROBE 2026-11-13 [SHADOWGL] (remove with the other shadow probes; cleanup entry in
    // docs/agent-handoff.md). User report: BSL at noon renders the whole landscape as if it were in
    // shadow, while the map, its depth band and both matrix pairs are correct (verified 2026-11-12,
    // V-02) and Complementary - which runs the same engine path, including the
    // shadowProjectionInverse round-trip in its shadow vertex shader - is correct. The remaining
    // difference is how the depth texture is sampled: BSL declares sampler2DShadow in composite,
    // Complementary declares sampler2D there and compares the raw depth itself. If
    // GL_TEXTURE_COMPARE_MODE is not actually enabled on the shadow textures, a sampler2DShadow read
    // returns the stored depth (0.4-0.6 on these packs after the pack's own z*0.2) instead of a 0/1
    // comparison, which dims all direct sunlight uniformly and shifts as the depth distribution
    // moves with the time of day. This reads the state back instead of trusting the call that is
    // supposed to set it.
    private static long iris$lastShadowGlLog;

    // TEMPORARY PROBE 2026-11-14 [SHADOWPNG] (cleanup entry in docs/agent-handoff.md).
    private static long iris$lastShadowPng = 0L;
    private static int iris$shadowPngIndex = 0;

    private void iris$dumpShadowMapPng(float[] pixels) {
        long now = System.currentTimeMillis();

        if (now - iris$lastShadowPng < 30000L) {
            return;
        }

        iris$lastShadowPng = now;

        final int size = 512;
        final int step = Math.max(1, resolution / size);

        java.awt.image.BufferedImage image =
                new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_RGB);

        for (int y = 0; y < size; y++) {
            // GL writes depth with the origin at the bottom-left; flip so the PNG reads upright.
            int row = (size - 1 - y) * step * resolution;

            for (int x = 0; x < size; x++) {
                float depth = pixels[row + (x * step)];
                int value;

                if (depth >= 0.999F) {
                    // Cleared texel: nothing was rasterised here.
                    value = 0;
                } else {
                    // The pack stores 0.5 + 0.1 * ndc, so real geometry sits in 0.4..0.6. Stretch
                    // that band over the full 8-bit range so the silhouette is readable.
                    value = (int) (Math.max(0.0F, Math.min(1.0F, (depth - 0.25F) / 0.35F)) * 255.0F);
                }

                image.setRGB(x, y, (value << 16) | (value << 8) | value);
            }
        }

        java.io.File out = new java.io.File(net.minecraft.client.Minecraft.getMinecraft().gameDir,
                "shadowmap-probe-" + (iris$shadowPngIndex++) + ".png");

        try {
            javax.imageio.ImageIO.write(image, "png", out);
            Iris.logger.info("[SHADOWPNG] wrote {}", out.getAbsolutePath());
        } catch (java.io.IOException e) {
            Iris.logger.warn("[SHADOWPNG] write failed", e);
        }
    }

    private void shadowMapProbe(String stage) {
        long now = System.currentTimeMillis();

        if (iris$shadowBandPairPending) {
            // Second readback of a window opened by the terrain call: always runs.
            iris$shadowBandPairPending = false;
        } else {
            if (now - iris$lastShadowMapLog < 5000L) {
                return;
            }

            iris$lastShadowMapLog = now;
            iris$shadowBandPairPending = "terrain".equals(stage);
        }

        // TEMPORARY PROBE 2026-11-13 [SHADOWGL]: same readback during rendering, to catch anything
        // that re-creates the depth textures or resets their parameters after construction.
        shadowGlProbe("render");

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
            // Eight equal bins over [0,1). Only texels with real depth are counted, so the bins sum
            // to `occluded`. A pack whose own vertex shader compresses z must show its whole mass in
            // the two middle bins; mass anywhere else names the depth range that some other draw
            // wrote.
            int[] bins = new int[8];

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

                    int bin = (int) (depth * 8.0F);

                    if (bin < 0) {
                        bin = 0;
                    } else if (bin > 7) {
                        bin = 7;
                    }

                    bins[bin]++;
                }
            }

            Iris.logger.info("[SHADOWMAP] stage={} res={} complete={} occluded={}/{} ({}%) min={} max={} mean={} above06={} below04={} glErr={} hist=[{},{},{},{},{},{},{},{}]",
                    stage, resolution, complete, occluded, pixels.length, (100.0 * occluded / pixels.length),
                    min, max, occluded == 0 ? -1.0 : sum / occluded, abovePointSix, belowPointFour, err,
                    bins[0], bins[1], bins[2], bins[3], bins[4], bins[5], bins[6], bins[7]);

            // TEMPORARY PROBE 2026-11-14 [SHADOWPNG]: the 32x16 ASCII cannot distinguish "the map
            // holds the terrain silhouette, sampled through a wrong transform" from "the map holds
            // one stretched blob". Those two need opposite fixes, and the report that the whole
            // shadowed region ignores the landscape is exactly what both look like from the screen.
            // This writes the depth texture out as a PNG so the map can be inspected directly.
            iris$dumpShadowMapPng(pixels);

            // TEMPORARY PROBE 2026-11-14 [SHADOWHIT] (remove with the other shadow probes; cleanup
            // entry in docs/agent-handoff.md). Every matrix path now measures correct: the terrain's
            // u_ModelViewProjectionMatrix equals the engine's shadow matrix, the camera looks from
            // the sun (dot = -1), and the feet project to the depth their 1.62 m drop predicts. The
            // remaining question is whether the map actually stores the surface under those texels.
            // This reads the map's own depth at the texel the camera and the player's feet project
            // to and prints it next to the depth the same projection predicts. On open flat ground
            // the feet texel must contain the ground, i.e. map ~= feetZ; a constant difference means
            // the geometry in the map sits at a different place along the light axis than the shader
            // samples, which no earlier probe could see.
            if (MODELVIEW != null && PROJECTION != null) {
                float[] hitMv = ((Matrix4fAccess) (Object) MODELVIEW).copyIntoArray();
                float[] hitPj = ((Matrix4fAccess) (Object) PROJECTION).copyIntoArray();
                float[] camUv = projectToShadowMap(hitPj, hitMv, 0.0F, 0.0F, 0.0F);
                float[] feetUv = projectToShadowMap(hitPj, hitMv, 0.0F, -1.62F, 0.0F);
                float[] distorted = distortShadowUv(feetUv[0], feetUv[1], 0.9F);

                Iris.logger.info("[SHADOWHIT] cam uv=({}, {}, {}) predC={} map={} | feet uv=({}, {}, {}) predC={} map={}"
                                + " | dist uv=({}, {}) map={}",
                        camUv[0], camUv[1], camUv[2], compressedDepth(camUv[2]),
                        sampleShadowDepth(pixels, camUv[0], camUv[1]),
                        feetUv[0], feetUv[1], feetUv[2], compressedDepth(feetUv[2]),
                        sampleShadowDepth(pixels, feetUv[0], feetUv[1]),
                        distorted[0], distorted[1],
                        sampleShadowDepth(pixels, distorted[0], distorted[1]));
            }

            // TEMPORARY PROBE 2026-11-14 [SHADOWBOX] (remove with the other shadow probes; cleanup
            // entry in docs/agent-handoff.md). [SHADOWHIT] came back with map=1.0 everywhere, but the
            // log shows the camera frozen at y=133 for every sample after the first, so the probe was
            // reading air: the map's centre is the camera's own position, and a player in flight has
            // nothing under the eye. This probe therefore ignores the player's footing entirely and
            // describes the map itself: bounding box and centroid of every texel that is not at the
            // far plane, plus a 32x16 ASCII occupancy grid of the whole map. If the terrain in the map
            // is a coherent landscape centred on the projected camera position, sampling is
            // consistent and the defect is in the pack's shading. If the blob is displaced, the
            // displacement direction and distance are the bug.
            shadowBoxProbe(pixels);

            // TEMPORARY PROBE 2026-11-14 [SHADOWGRID]: map content against raycast ground truth.
            shadowGridProbe(pixels);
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

    // TEMPORARY PROBE 2026-11-14 [SHADOWBOX] print limit: three grids per session is enough to see
    // the shape, and it keeps the log readable.
    private static int iris$shadowBoxPrints;

    private void shadowBoxProbe(float[] pixels) {
        final int cellsX = 32;
        final int cellsY = 16;

        int[] occupied = new int[cellsX * cellsY];
        int[] total = new int[cellsX * cellsY];

        int minX = resolution;
        int minY = resolution;
        int maxX = -1;
        int maxY = -1;
        double sumX = 0.0;
        double sumY = 0.0;
        int occupiedCount = 0;

        for (int y = 0; y < resolution; y++) {
            int cellRow = (y * cellsY / resolution) * cellsX;
            int row = y * resolution;

            for (int x = 0; x < resolution; x++) {
                int cell = cellRow + x * cellsX / resolution;
                total[cell]++;

                float depth = pixels[row + x];

                if (depth >= 0.999F) {
                    continue;
                }

                occupied[cell]++;
                occupiedCount++;

                if (x < minX) {
                    minX = x;
                }

                if (x > maxX) {
                    maxX = x;
                }

                if (y < minY) {
                    minY = y;
                }

                if (y > maxY) {
                    maxY = y;
                }

                sumX += x;
                sumY += y;
            }
        }

        float[] playerUv = null;

        if (MODELVIEW != null && PROJECTION != null) {
            playerUv = projectToShadowMap(
                    ((Matrix4fAccess) (Object) PROJECTION).copyIntoArray(),
                    ((Matrix4fAccess) (Object) MODELVIEW).copyIntoArray(),
                    0.0F, 0.0F, 0.0F);
        }

        Iris.logger.info("[SHADOWBOX] occ={} bbox=({}, {})-({}, {}) centroid=({}, {}) player=({}, {})",
                occupiedCount,
                minX / (float) resolution, minY / (float) resolution,
                maxX / (float) resolution, maxY / (float) resolution,
                occupiedCount == 0 ? -1.0 : sumX / occupiedCount / resolution,
                occupiedCount == 0 ? -1.0 : sumY / occupiedCount / resolution,
                playerUv == null ? Float.NaN : playerUv[0],
                playerUv == null ? Float.NaN : playerUv[1]);

        if (iris$shadowBoxPrints++ >= 3) {
            return;
        }

        for (int cy = cellsY - 1; cy >= 0; cy--) {
            StringBuilder line = new StringBuilder(cellsX);

            for (int cx = 0; cx < cellsX; cx++) {
                int cell = cy * cellsX + cx;
                int filled = occupied[cell];
                int all = total[cell];

                if (filled == 0) {
                    line.append(' ');
                } else if (filled * 2 >= all) {
                    line.append('#');
                } else if (filled * 20 >= all) {
                    line.append('+');
                } else {
                    line.append('.');
                }
            }

            Iris.logger.info("[SHADOWBOX] |{}|", line);
        }
    }

    // TEMPORARY PROBE 2026-11-14 [SHADOWGRID] (remove with the other shadow probes; cleanup entry
    // in docs/agent-handoff.md). Every previous probe was self-referential: [SHADOWMVP] compared a
    // uniform with the product it is built from, [SHADOWDIR] compared the shadow camera with the
    // pack's own sun uniform, [SHADOWX] compared the loaded GL matrix with the matrix it was loaded
    // from. None of them tested the map against the world. This does: it raycasts the ground at 25
    // points around the player, projects each surface point through the *engine's own* shadow
    // matrices with the same camera-relative anchor the chunk draw uses (the interpolated feet
    // position, not the eye), reads the map at the resulting texel, and prints it next to the depth
    // that point predicts. It also raycasts toward the sun for each point, so "an occluder should be
    // in front of this texel" is ground truth rather than an assumption.
    // Legend: raw/warp = what the map holds at the projected uv (raw and after BSL's shadowMapBias
    // warp); want = S if a caster blocks the sun, L if the surface is lit.
    //   G map depth == surface depth   F something in front   B something behind
    //   . nothing at all (clear value)  ? block not loaded
    // Kill criteria:
    //   raw full of G/F that agrees with want -> the map is correct under the engine's projection;
    //       the defect is in the pack-side sampling path or in the residual round trip measured by
    //       [SHADOWMAT], not in the rasterisation.
    //   raw full of '.' or systematically G where want is S -> the terrain in the map is displaced
    //       from where the shader samples; the class of displacement names the cause.
    //   raw good but warp bad (or the reverse) -> the warp applied at rasterisation and the warp
    //       applied at sampling disagree, which stretches shadows without rotating them.
    private static long iris$lastShadowGridLog;
    private static int iris$shadowGridPrints;

    private void shadowGridProbe(float[] pixels) {
        long now = System.currentTimeMillis();

        if (now - iris$lastShadowGridLog < 5000L) {
            return;
        }

        iris$lastShadowGridLog = now;

        if (MODELVIEW == null || PROJECTION == null) {
            return;
        }

        WorldClient world = Minecraft.getMinecraft().world;
        Entity viewEntity = Minecraft.getMinecraft().getRenderViewEntity();

        if (world == null || viewEntity == null) {
            return;
        }

        // The chunk draw anchors its model offsets on the interpolated *feet* position
        // (Relictium MixinWorldRenderer#renderBlockLayer), while the shadow model-view is built
        // around the interpolated *eye* position. The probe has to use the same anchor as the draw.
        float tickDelta = CapturedRenderingState.INSTANCE.getTickDelta();
        double feetX = viewEntity.lastTickPosX + (viewEntity.posX - viewEntity.lastTickPosX) * tickDelta;
        double feetY = viewEntity.lastTickPosY + (viewEntity.posY - viewEntity.lastTickPosY) * tickDelta;
        double feetZ = viewEntity.lastTickPosZ + (viewEntity.posZ - viewEntity.lastTickPosZ) * tickDelta;

        float[] mv = ((Matrix4fAccess) (Object) MODELVIEW).copyIntoArray();
        float[] pj = ((Matrix4fAccess) (Object) PROJECTION).copyIntoArray();

        Vector4f sun = new CelestialUniforms(sunPathRotation).getShadowLightPositionInWorldSpace();
        double sunLength = Math.sqrt(sun.x * sun.x + sun.y * sun.y + sun.z * sun.z);

        if (sunLength < 1.0E-6D) {
            return;
        }

        double sunX = sun.x / sunLength;
        double sunY = sun.y / sunLength;
        double sunZ = sun.z / sunLength;

        final int[] offsets = {-80, -40, 0, 40, 80};
        final float tolerance = 0.002F;
        final int cells = offsets.length;

        StringBuilder[] rawRows = new StringBuilder[cells];
        StringBuilder[] warpRows = new StringBuilder[cells];
        StringBuilder[] wantRows = new StringBuilder[cells];

        for (int row = 0; row < cells; row++) {
            rawRows[row] = new StringBuilder(cells);
            warpRows[row] = new StringBuilder(cells);
            wantRows[row] = new StringBuilder(cells);
        }

        int correct = 0;
        int leak = 0;
        int phantom = 0;
        int nothing = 0;
        int behind = 0;
        int unloaded = 0;

        int baseX = (int) Math.floor(feetX);
        int baseZ = (int) Math.floor(feetZ);

        for (int row = 0; row < cells; row++) {
            int bz = baseZ + offsets[row];

            for (int column = 0; column < cells; column++) {
                int bx = baseX + offsets[column];

                boolean loaded = world.isBlockLoaded(new BlockPos(bx, 64, bz));
                RayTraceResult ground = loaded
                        ? world.rayTraceBlocks(new Vec3d(bx + 0.5D, 255.0D, bz + 0.5D),
                                               new Vec3d(bx + 0.5D, 0.0D, bz + 0.5D))
                        : null;

                if (ground == null) {
                    unloaded++;
                    rawRows[row].append('?');
                    warpRows[row].append('?');
                    wantRows[row].append('?');
                    continue;
                }

                double worldX = ground.hitVec.x;
                double worldY = ground.hitVec.y + 0.02D;
                double worldZ = ground.hitVec.z;

                // Ground truth for "is this point in shadow": step away from the surface along the
                // light axis before tracing so the surface block cannot shadow itself.
                boolean castShadow = world.rayTraceBlocks(
                        new Vec3d(worldX + sunX * 0.1D, worldY + sunY * 0.1D, worldZ + sunZ * 0.1D),
                        new Vec3d(worldX + sunX * 256.0D, worldY + sunY * 256.0D,
                                worldZ + sunZ * 256.0D)) != null;

                float[] projected = projectToShadowMap(pj, mv,
                        (float) (worldX - feetX), (float) (worldY - feetY), (float) (worldZ - feetZ));
                float predicted = compressedDepth(projected[2]);

                char raw = classifyShadowSample(
                        sampleShadowDepth(pixels, projected[0], projected[1]), predicted, tolerance);
                float[] warped = distortShadowUv(projected[0], projected[1], 0.9F);
                char warp = classifyShadowSample(
                        sampleShadowDepth(pixels, warped[0], warped[1]), predicted, tolerance);

                rawRows[row].append(raw);
                warpRows[row].append(warp);
                wantRows[row].append(castShadow ? 'S' : 'L');

                if (castShadow ? raw == 'F' : raw == 'G') {
                    correct++;
                } else if (castShadow && raw == 'G') {
                    leak++;
                } else if (!castShadow && raw == 'F') {
                    phantom++;
                } else if (raw == '.') {
                    nothing++;
                } else if (raw == 'B') {
                    behind++;
                }
            }
        }

        Iris.logger.info("[SHADOWGRID] feet=({}, {}, {}) sun=({}, {}, {}) rd={} layers={}"
                        + " rawCorrect={} leak={} phantom={} nothing={} behind={} unloaded={}",
                feetX, feetY, feetZ, sunX, sunY, sunZ,
                Minecraft.getMinecraft().gameSettings.renderDistanceChunks, terrainLayersDrawn,
                correct, leak, phantom, nothing, behind, unloaded);

        if (iris$shadowGridPrints++ >= 4) {
            return;
        }

        // Rows run from the most negative Z to the most positive, one row per 5 s sample.
        for (int row = 0; row < cells; row++) {
            Iris.logger.info("[SHADOWGRID] raw  |{}| warp |{}| want |{}|",
                    rawRows[row], warpRows[row], wantRows[row]);
        }
    }

    private static char classifyShadowSample(float map, float predicted, float tolerance) {
        if (Float.isNaN(map)) {
            return '?';
        }

        if (map >= 0.999F) {
            return '.';
        }

        if (Math.abs(map - predicted) <= tolerance) {
            return 'G';
        }

        return map < predicted ? 'F' : 'B';
    }

    // TEMPORARY PROBE 2026-11-14 [SHADOWHIT]: the map stores `0.5 + 0.1 * ndc_z` because every
    // shadow vertex shader (the pack's own, and therefore the patched chunk variant) writes
    // `gl_Position.z *= 0.2` to buy precision from a 16-bit depth attachment. A raw projected
    // uv.z of 0.5 + 0.5 * ndc_z is therefore NOT comparable with a texel of that map; this
    // converts one to the other.
    private static float compressedDepth(float uvZ) {
        return 0.5F + (uvZ - 0.5F) * 0.2F;
    }

    // TEMPORARY PROBE 2026-11-14 [SHADOWHIT]: the same warp the shadow vertex shader applies,
    // `ndc.xy /= length(ndc.xy) * bias + (1 - bias)`, applied to a projected uv. `bias` is BSL's
    // shadowMapBias (1 - 25.6 / shadowDistance = 0.9 at 256), which is a pack constant the engine
    // never sees; it is a probe argument, not a port assumption.
    private static float[] distortShadowUv(float u, float v, float bias) {
        float ndcX = (u - 0.5F) * 2.0F;
        float ndcY = (v - 0.5F) * 2.0F;
        float distance = (float) Math.sqrt(ndcX * ndcX + ndcY * ndcY);
        float factor = distance * bias + (1.0F - bias);

        if (Math.abs(factor) < 1.0E-5F) {
            factor = 1.0E-5F;
        }

        return new float[]{ndcX / factor * 0.5F + 0.5F, ndcY / factor * 0.5F + 0.5F};
    }

    // TEMPORARY PROBE 2026-11-14 [SHADOWHIT]: returns the map depth at the given uv, or NaN when
    // the point is outside the map. `resolution` is the live shadow map size.
    private float sampleShadowDepth(float[] pixels, float u, float v) {        int x = (int) (u * resolution);
        int y = (int) (v * resolution);

        if (x < 0 || y < 0 || x >= resolution || y >= resolution) {
            return Float.NaN;
        }

        return pixels[y * resolution + x];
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
            projMatrix = ShadowMatrices.createPerspectiveMatrix(this.fov, nearPlane, farPlane);
        } else {
            projMatrix = ShadowMatrices.createOrthoMatrix(halfPlaneLength, nearPlane, farPlane);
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

            // TEMPORARY PROBE 2026-11-16 [SHADOWBAND]: separates "the shadow program itself writes
            // strays" from "the vanilla entity path writes them".
            shadowMapProbe("terrain");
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
        shadowMapProbe("final");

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
