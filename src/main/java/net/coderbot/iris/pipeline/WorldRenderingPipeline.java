package net.coderbot.iris.pipeline;

import net.coderbot.iris.gbuffer_overrides.matching.InputAvailability;
import net.coderbot.iris.gbuffer_overrides.matching.SpecialCondition;
import net.coderbot.iris.gbuffer_overrides.state.RenderTargetStateListener;
import net.coderbot.iris.shaderpack.CloudSetting;
import net.coderbot.iris.shaderpack.ParticleRenderingSettings;
import net.coderbot.iris.uniforms.FrameUpdateNotifier;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.LevelRenderer;

import java.util.List;
import java.util.OptionalInt;

public interface WorldRenderingPipeline {
    void beginLevelRendering();

    void renderShadows(LevelRenderer levelRenderer, ActiveRenderInfo camera);

    void addDebugText(List<String> messages);

    OptionalInt getForcedShadowRenderDistanceChunksForDisplay();

    WorldRenderingPhase getPhase();

    void setPhase(WorldRenderingPhase phase);

    void beginSodiumTerrainRendering();

    void endSodiumTerrainRendering();

    void setOverridePhase(WorldRenderingPhase phase);

    void setInputs(InputAvailability availability);

    void setSpecialCondition(SpecialCondition special);

    void syncProgram();

    RenderTargetStateListener getRenderTargetStateListener();

    int getCurrentNormalTexture();

    int getCurrentSpecularTexture();

    void onBindTexture(int id);

    void beginHand();

    /**
     * True while the world pass is between {@link #beginLevelRendering()} and
     * {@link #finalizeLevelRendering()}.
     *
     * <p>1.12.2 depth preservation: vanilla performs {@code GlStateManager.clear(256)} immediately
     * before {@code renderHand} (EntityRenderer.renderWorldPass:1491) and the port's gbuffer
     * framebuffer is still bound at that point, so the clear erases the world depth stored in
     * {@code RenderTargets.mainDepth} (= {@code depthtex0}). The hand is then drawn into an empty
     * depth buffer with its own projection (near 0.05, far * 2), which later makes composite's
     * {@code gbufferProjectionInverse} reconstruction of {@code viewPos} meaningless at hand
     * pixels. That clear must therefore be suppressed while a deferred pipeline is active.</p>
     */
    boolean isLevelRendering();

    void beginTranslucents();

    /**
     * Called when the TRANSLUCENT terrain layer finishes rendering. Debug instrumentation
     * point (restored from the build-2156 reference); no-op by default.
     */
    default void debugPostTranslucent() {
        // No-op by default.
    }

    void finalizeLevelRendering();

    void destroy();

    SodiumTerrainPipeline getSodiumTerrainPipeline();

    FrameUpdateNotifier getFrameUpdateNotifier();

    boolean shouldDisableVanillaEntityShadows();

    boolean shouldDisableDirectionalShading();

    CloudSetting getCloudSetting();

    boolean shouldRenderUnderwaterOverlay();

    boolean shouldRenderVignette();

    boolean shouldRenderSun();

    boolean shouldRenderMoon();

    boolean shouldWriteRainAndSnowToDepthBuffer();

    ParticleRenderingSettings getParticleRenderingSettings();

    /**
     * Derived from {@link #getParticleRenderingSettings()} so the old OptiFine-style
     * {@code particles.before.deferred} flag has one source of truth instead of separate state.
     */
    default boolean shouldRenderParticlesBeforeDeferred() {
        return getParticleRenderingSettings() == ParticleRenderingSettings.BEFORE;
    }

    boolean allowConcurrentCompute();

    float getSunPathRotation();
}
