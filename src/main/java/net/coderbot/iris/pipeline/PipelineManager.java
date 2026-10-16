package net.coderbot.iris.pipeline;

import me.jellysquid.mods.sodium.client.gl.shader.IShaderPipeline;
import me.jellysquid.mods.sodium.client.gl.shader.ShaderPipelineManager;
import net.minecraft.client.renderer.GlStateManager;
import net.coderbot.iris.Iris;
import net.coderbot.iris.block_rendering.BlockRenderingSettings;
import net.coderbot.iris.gl.sampler.SamplerLimits;
import net.coderbot.iris.shaderpack.materialmap.NamespacedId;
import net.coderbot.iris.uniforms.SystemTimeUniforms;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL13;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

public class PipelineManager {
    private static PipelineManager instance;
    private final Function<NamespacedId, WorldRenderingPipeline> pipelineFactory;
    private final Map<NamespacedId, WorldRenderingPipeline> pipelinesPerDimension = new HashMap<>();
    private WorldRenderingPipeline pipeline = new FixedFunctionWorldRenderingPipeline();
    private int versionCounterForSodiumShaderReload = 0;

    public PipelineManager(Function<NamespacedId, WorldRenderingPipeline> pipelineFactory) {
        this.pipelineFactory = pipelineFactory;
    }

    public WorldRenderingPipeline preparePipeline(NamespacedId currentDimension) {
        if (!pipelinesPerDimension.containsKey(currentDimension)) {
            SystemTimeUniforms.COUNTER.reset();
            SystemTimeUniforms.TIMER.reset();

            Iris.logger.info("Creating pipeline for dimension {}", currentDimension);
            WorldRenderingPipeline previousPipeline = this.pipeline;
            pipeline = pipelineFactory.apply(currentDimension);
            pipelinesPerDimension.put(currentDimension, pipeline);

            // ShaderPipelineManager.setActivePipeline() deletes the previously active pipeline when it is
            // replaced. Drop it from our registry first, otherwise it stays in pipelinesPerDimension as a
            // destroyed pipeline and a later destroyPipeline() would throw on its already-deleted render
            // targets (leaving the map uncleared and poisoning every subsequent toggle/unload).
            if (previousPipeline != null && previousPipeline != pipeline) {
                pipelinesPerDimension.entrySet().removeIf(entry -> entry.getValue() == previousPipeline);

                // DeferredWorldRenderingPipeline.delete() does not destroy a pipeline that is still the
                // active one (see the comment there), so the replace path inside
                // ShaderPipelineManager.setActivePipeline() would leave this pipeline's GL resources
                // allocated on a dimension switch. Destroy it explicitly (idempotent).
                previousPipeline.destroy();
            }

            // Register the pipeline with Relictium's ShaderPipelineManager so Sodium delegates chunk rendering to it
            if (pipeline instanceof IShaderPipeline) {
                ShaderPipelineManager.setActivePipeline((IShaderPipeline) pipeline);
            } else {
                ShaderPipelineManager.setActivePipeline(null);
            }

            if (BlockRenderingSettings.INSTANCE.isReloadRequired()) {
                if (Minecraft.getMinecraft().renderGlobal != null) {
                    Minecraft.getMinecraft().renderGlobal.setWorldAndLoadRenderers(Minecraft.getMinecraft().world);
                }

                BlockRenderingSettings.INSTANCE.clearReloadRequired();
            }
        } else {
            pipeline = pipelinesPerDimension.get(currentDimension);

            // Register the cached pipeline with ShaderPipelineManager, but only when it actually changed.
            // preparePipeline is called once per frame; the unconditional setActivePipeline() below used to
            // log "Installed shader pipeline"/"Restored default shader pipeline" every frame (5960 lines in
            // the 14:37:02 window) and to re-register pipelines that Relictium had already torn down.
            if (pipeline instanceof IShaderPipeline) {
                if (ShaderPipelineManager.getActivePipeline() != pipeline) {
                    ShaderPipelineManager.setActivePipeline((IShaderPipeline) pipeline);
                }
            } else {
                if (ShaderPipelineManager.getActivePipeline() != null) {
                    ShaderPipelineManager.setActivePipeline(null);
                }
            }
        }

        return pipeline;
    }

    @Nullable
    public WorldRenderingPipeline getPipelineNullable() {
        return pipeline;
    }

    public Optional<WorldRenderingPipeline> getPipeline() {
        return Optional.ofNullable(pipeline);
    }

    /**
     * In IrisChunkProgramOverrides#getProgramOverride,
     * it uses version counter to check whether to reload sodium shaders.
     * This fixes a compat issue with Immersive Portals(#1188).
     * Immersive Portals may load multiple client dimensions at the same time,
     * and every dimension corresponds to a IrisChunkProgramOverrides object.
     * Multiple dimensions (mod dimensions that fallback to overworld shaders) may use the same pipeline.
     * This ensures that the sodium shader for each dimension will get properly reloaded.
     */
    public int getVersionCounterForSodiumShaderReload() {
        return versionCounterForSodiumShaderReload;
    }

    /**
     * Destroys all the current pipelines.
     *
     * <p>This method is <b>EXTREMELY DANGEROUS!</b> It is a huge potential source of hard-to-trace inconsistencies
     * in program state. You must make sure that you <i>immediately</i> re-prepare the pipeline after destroying
     * it to prevent the program from falling into an inconsistent state.</p>
     *
     * <p>In particular, </p>
     *
     * @see <a href="https://github.com/IrisShaders/Iris/issues/1330">this GitHub issue</a>
     */
    public void destroyPipeline() {
        // Clear the active pipeline in Relictium's ShaderPipelineManager FIRST: setActivePipeline(null) makes
        // Relictium delete the currently active pipeline via its own replace path while it is still alive.
        // Doing this after the destroy loop used to double-delete an already-destroyed pipeline.
        ShaderPipelineManager.setActivePipeline(null);

        pipelinesPerDimension.forEach((dimensionId, pipeline) -> {
            Iris.logger.info("Destroying pipeline {}", dimensionId);
            resetTextureState();
            try {
                pipeline.destroy();
            } catch (RuntimeException e) {
                // Never let a single pipeline abort the teardown: an earlier failure used to leave the map
                // uncleared, so every later toggle/unload failed with "Attempted to use a deleted composite
                // render target" (and quitting to title crashed).
                Iris.logger.error("Failed to destroy pipeline {}; continuing with the remaining pipelines", dimensionId, e);
            }
        });

        pipelinesPerDimension.clear();
        pipeline = null;
        versionCounterForSodiumShaderReload++;
    }

    private void resetTextureState() {
        // Unbind all textures
        //
        // This is necessary because we don't want destroyed render target textures to remain bound to certain texture
        // units. Vanilla appears to properly rebind all textures as needed, and we do so too, so this does not cause
        // issues elsewhere.
        //
        // Without this code, there will be weird issues when reloading certain shaderpacks.
        // Restored from the build-2156 reference (F2): use the driver's real texture unit
        // limit. The hardcoded 8 left every higher unit untouched by a reload.
        int maxUnits = SamplerLimits.get().getMaxTextureUnits();

        for (int i = 0; i < maxUnits; i++) {
            GlStateManager.setActiveTexture(GL13.GL_TEXTURE0 + i);
            GlStateManager.bindTexture(0);
        }

        // Set the active texture unit to unit 0
        //
        // This seems to be what most code expects. It's a sane default in any case.
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
    }
}
