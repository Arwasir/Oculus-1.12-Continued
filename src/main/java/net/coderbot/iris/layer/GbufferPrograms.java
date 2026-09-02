package net.coderbot.iris.layer;

import net.coderbot.iris.Iris;
import net.coderbot.iris.gbuffer_overrides.matching.SpecialCondition;
import net.coderbot.iris.gl.state.StateUpdateNotifiers;
import net.coderbot.iris.pipeline.WorldRenderingPhase;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;

public class GbufferPrograms {
    private static boolean entities;
    private static boolean blockEntities;
    private static boolean outline;
    private static Runnable phaseChangeListener;

    static {
        StateUpdateNotifiers.phaseChangeNotifier = listener -> phaseChangeListener = listener;
    }

    private static void checkReentrancy() {
        if (entities || blockEntities || outline) {
            throw new IllegalStateException("GbufferPrograms in weird state, tried to call begin function when entities = "
                    + entities + ", blockEntities = " + blockEntities + ", outline = " + outline);
        }
    }

    public static void beginEntities() {
        checkReentrancy();
        setPhase(WorldRenderingPhase.ENTITIES);
        entities = true;
        // Entities assume default GL state (mc-source): blend OFF, active unit 0, depth on,
        // cull on, standard depth/alpha funcs. A prior pass (shadow/composite/terrain) can leak
        // an enabled additive blend (makes mobs glow) or a non-zero active unit (misbinds the
        // atlas). Entity renderers never re-assert these. The entity path does NOT call
        // Pass.use() (which would otherwise re-apply a leaked blend via restore()), so a reset
        // placed here survives into the entity draw. Observed after shader reload (Cluster C).
        resetEntityGlState();
    }

    public static void endEntities() {
        if (!entities) {
            throw new IllegalStateException("GbufferPrograms in weird state, tried to call endEntities when entities = false");
        }

        setPhase(WorldRenderingPhase.NONE);
        entities = false;
    }

    public static void beginOutline() {
        checkReentrancy();
        setPhase(WorldRenderingPhase.OUTLINE);
        outline = true;
    }

    public static void endOutline() {
        if (!outline) {
            throw new IllegalStateException("GbufferPrograms in weird state, tried to call endOutline when outline = false");
        }

        setPhase(WorldRenderingPhase.NONE);
        outline = false;
    }

    public static void beginBlockEntities() {
        checkReentrancy();
        setPhase(WorldRenderingPhase.BLOCK_ENTITIES);
        blockEntities = true;
        // Same GL-state reset as beginEntities(): block entities also assume default state and
        // never re-assert it. See beginEntities() for the rationale.
        resetEntityGlState();
    }

    // Reset GL state that entity / block-entity rendering assumes is at a default but a prior
    // pass may have left non-default. Entity renderers never re-assert these (mc-source). A
    // leaked additive blend makes entities glow; a non-zero active unit misbinds the atlas.
    private static void resetEntityGlState() {
        GlStateManager.disableBlend();
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GlStateManager.enableDepth();
        GlStateManager.enableCull();
        GlStateManager.depthFunc(515);
        GlStateManager.alphaFunc(516, 0.1F);
    }

    public static void endBlockEntities() {
        if (!blockEntities) {
            throw new IllegalStateException("GbufferPrograms in weird state, tried to call endBlockEntities when blockEntities = false");
        }

        setPhase(WorldRenderingPhase.NONE);
        blockEntities = false;
    }

    public static WorldRenderingPhase getCurrentPhase() {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();

        if (pipeline != null) {
            return pipeline.getPhase();
        } else {
            return WorldRenderingPhase.NONE;
        }
    }

    private static void setPhase(WorldRenderingPhase phase) {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();

        if (pipeline != null) {
            pipeline.setPhase(phase);
        }
    }

    public static void setOverridePhase(WorldRenderingPhase phase) {
        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();

        if (pipeline != null) {
            pipeline.setOverridePhase(phase);
        }
    }

    public static void runPhaseChangeNotifier() {
        if (phaseChangeListener != null) {
            phaseChangeListener.run();
        }
    }

    public static void setupSpecialRenderCondition(SpecialCondition override) {
        Iris.getPipelineManager().getPipeline().ifPresent(p -> p.setSpecialCondition(override));
    }

    public static void teardownSpecialRenderCondition(SpecialCondition override) {
        Iris.getPipelineManager().getPipeline().ifPresent(p -> p.setSpecialCondition(null));
    }

    public static void init() {
        // Empty initializer to run static
    }
}
