package net.coderbot.iris.compat.sodium.impl.shader_overrides;

import me.jellysquid.mods.sodium.client.gl.device.RenderDevice;
import me.jellysquid.mods.sodium.client.gl.shader.GlProgram;
import me.jellysquid.mods.sodium.client.gl.shader.GlShader;
import me.jellysquid.mods.sodium.client.gl.shader.ShaderConstants;
import me.jellysquid.mods.sodium.client.gl.shader.ShaderType;
import me.jellysquid.mods.sodium.client.render.chunk.passes.BlockRenderPass;
import me.jellysquid.mods.sodium.client.render.chunk.shader.ChunkProgram;
import me.jellysquid.mods.sodium.client.render.chunk.shader.ChunkShaderBindingPoints;
import net.coderbot.iris.Iris;
import net.coderbot.iris.compat.sodium.impl.IrisChunkShaderBindingPoints;
import net.coderbot.iris.gl.program.ProgramImages;
import net.coderbot.iris.gl.program.ProgramSamplers;
import net.coderbot.iris.gl.program.ProgramUniforms;
import net.coderbot.iris.pipeline.SodiumTerrainPipeline;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.coderbot.iris.shadows.ShadowRenderingState;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Optional;

public class IrisChunkProgramOverrides {
    private static final ShaderConstants EMPTY_CONSTANTS = ShaderConstants.builder().build();

    // TEMPORARY EXPERIMENT flag, see createVertexShader. REVERT after verdict.
    private static final boolean EXPERIMENT_FORK_CLIP = true;

    // TEMPORARY DEBUG (transparent-terrain hunt, 2026-09-06; REVERT after verdict!):
    // Reverted 2026-09-08 (2nd time): RED re-run PROVED color transport live
    // (vivid red reaches screen, graded to pink/white by distance) but the
    // short-circuit bypasses atlas sampling AND lighting, so real-albedo state
    // stays unverified — real textures decide next (see evidence-log).
    private static final boolean DEBUG_SOLID_RED = false;

    // TEMPORARY EXPERIMENT (transparent-terrain hunt, 2026-09-06; REVERT after verdict!):
    // remove ONLY the `if (color.a <= 1.0E-5f) discard;` line from the SOLID fragment,
    // keeping all sampling/lighting. Bilateral kill: terrain appears (any colors, depth
    // writes) -> the discard was killing everything (alpha~=0 from sampling/UVs);
    // still void -> discard exonerated together with red-proof geometry, leaving only
    // draw-time unknowns (indirect ranges beyond first, VAO slots at draw, FBO/viewport
    // at draw). Listed in docs/agent-handoff.md cleanup.
    private static final boolean EXPERIMENT_NO_DISCARD = true;

    // TEMPORARY build stamp (one-shot per JVM run): identifies EXACTLY which experiment
    // flags this build carries, ending all build-identity confusion from bare timestamps.
    // MUST be extended on every behavior change (lesson 2026-09-08: lightmap fix was
    // indistinguishable from the previous build in-log).
    static {
        Iris.logger.info("[BUILDSTAMP] forkclip={} solidred={}nodiscard={} lmmat=identity",
                EXPERIMENT_FORK_CLIP, DEBUG_SOLID_RED, EXPERIMENT_NO_DISCARD);
    }

    private final EnumMap<IrisTerrainPass, ChunkProgram> programs = new EnumMap<>(IrisTerrainPass.class);

    private int versionCounterForSodiumShaderReload = -1;

    private GlShader createVertexShader(RenderDevice device, IrisTerrainPass pass, SodiumTerrainPipeline pipeline) {
        Optional<String> irisVertexShader;

        if (pass == IrisTerrainPass.SHADOW) {
            irisVertexShader = pipeline.getShadowVertexShaderSource();
        } else if (pass == IrisTerrainPass.GBUFFER_SOLID) {
            irisVertexShader = pipeline.getTerrainVertexShaderSource();
        } else if (pass == IrisTerrainPass.GBUFFER_TRANSLUCENT) {
            irisVertexShader = pipeline.getTranslucentVertexShaderSource();
        } else {
            throw new IllegalArgumentException("Unknown pass type " + pass);
        }

        String source = irisVertexShader.orElse(null);

        if (source == null) {
            return null;
        }

        // TEMPORARY EXPERIMENT (transparent-terrain hunt, 2026-09-06; REVERT after verdict!):
        // force the SOLID vertex clip through Relictium's own u_ModelViewProjectionMatrix
        // (ActiveRenderInfo-fed, always correct — vanilla proves it every frame) instead of
        // the gbufferModelView pair chain. Same inputs (pos/scale/offset), same varyings,
        // same fragment (still DEBUG_SOLID_RED). Bilateral kill: red terrain lands -> the
        // V-chain (capture/synthesis/pair-consistency, i.e. everything argued for weeks)
        // was the problem and the fork formula is the permanent fix; still void -> vertex
        // math exonerated TOGETHER WITH everything else, leaving only draw-time unknowns
        // (indirect ranges beyond first, VAO slots at draw, FBO/viewport at draw).
        // Listed in docs/agent-handoff.md cleanup.
        if (EXPERIMENT_FORK_CLIP && pass == IrisTerrainPass.GBUFFER_SOLID) {
            String target = "gl_Position = gl_ProjectionMatrix * gbufferModelView * position;";
            if (source.contains(target)) {
                source = source.replace(target,
                        "gl_Position = u_ModelViewProjectionMatrix * vec4((iris_Pos * u_ModelScale) + iris_ModelOffset.xyz, 1.0);");
                Iris.logger.info("[FORKCLIP] solid vertex clip replaced with Relictium-MVP form");
            } else {
                Iris.logger.info("[FORKCLIP] target line NOT FOUND, experiment inactive for this shader");
            }
        }

        return new GlShader(device, ShaderType.VERTEX, new ResourceLocation("iris",
                "sodium-terrain-" + pass.toString().toLowerCase(Locale.ROOT) + ".vsh"), source, EMPTY_CONSTANTS);
    }

    private GlShader createGeometryShader(RenderDevice device, IrisTerrainPass pass, SodiumTerrainPipeline pipeline) {
        Optional<String> irisGeometryShader;

        if (pass == IrisTerrainPass.SHADOW) {
            irisGeometryShader = pipeline.getShadowGeometryShaderSource();
        } else if (pass == IrisTerrainPass.GBUFFER_SOLID) {
            irisGeometryShader = pipeline.getTerrainGeometryShaderSource();
        } else if (pass == IrisTerrainPass.GBUFFER_TRANSLUCENT) {
            irisGeometryShader = pipeline.getTranslucentGeometryShaderSource();
        } else {
            throw new IllegalArgumentException("Unknown pass type " + pass);
        }

        String source = irisGeometryShader.orElse(null);

        if (source == null) {
            return null;
        }

        return new GlShader(device, IrisShaderTypes.GEOMETRY, new ResourceLocation("iris",
                "sodium-terrain-" + pass.toString().toLowerCase(Locale.ROOT) + ".gsh"), source, EMPTY_CONSTANTS);
    }

    private GlShader createFragmentShader(RenderDevice device, IrisTerrainPass pass, SodiumTerrainPipeline pipeline) {
        Optional<String> irisFragmentShader;

        if (pass == IrisTerrainPass.SHADOW) {
            irisFragmentShader = pipeline.getShadowFragmentShaderSource();
        } else if (pass == IrisTerrainPass.GBUFFER_SOLID) {
            irisFragmentShader = pipeline.getTerrainFragmentShaderSource();
        } else if (pass == IrisTerrainPass.GBUFFER_TRANSLUCENT) {
            irisFragmentShader = pipeline.getTranslucentFragmentShaderSource();
        } else {
            throw new IllegalArgumentException("Unknown pass type " + pass);
        }

        String source = irisFragmentShader.orElse(null);

        if (source == null) {
            return null;
        }

        if (DEBUG_SOLID_RED && pass == IrisTerrainPass.GBUFFER_SOLID) {
            int mainIdx = source.indexOf("void main() {");
            if (mainIdx >= 0) {
                source = source.substring(0, mainIdx) + "void main() { gl_FragData[0] = vec4(1.0, 0.0, 0.0, 1.0); return;"
                        + source.substring(mainIdx + "void main() {".length());
                Iris.logger.info("[DEBUGRED] solid terrain fragment short-circuited to red");
            }
        }

        if (EXPERIMENT_NO_DISCARD && pass == IrisTerrainPass.GBUFFER_SOLID) {
            String target = "if (color.a <= 1.0E-5f) discard;";
            if (source.contains(target)) {
                source = source.replace(target, "");
                Iris.logger.info("[NODISCARD] alpha-discard removed from solid terrain fragment");
            } else {
                Iris.logger.info("[NODISCARD] target line NOT FOUND, experiment inactive for this shader");
            }
        }

        return new GlShader(device, ShaderType.FRAGMENT, new ResourceLocation("iris",
                "sodium-terrain-" + pass.toString().toLowerCase(Locale.ROOT) + ".fsh"), source, EMPTY_CONSTANTS);
    }

    @Nullable
    private ChunkProgram createShader(RenderDevice device, IrisTerrainPass pass, SodiumTerrainPipeline pipeline) {
        GlShader vertShader = createVertexShader(device, pass, pipeline);
        GlShader geomShader = createGeometryShader(device, pass, pipeline);
        GlShader fragShader = createFragmentShader(device, pass, pipeline);

        if (vertShader == null || fragShader == null) {
            if (vertShader != null) {
                vertShader.delete();
            }

            if (geomShader != null) {
                geomShader.delete();
            }

            if (fragShader != null) {
                fragShader.delete();
            }

            // TODO: Partial shader programs?
            return null;
        }

        try {
            GlProgram.Builder builder = GlProgram.builder(new ResourceLocation("sodium", "chunk_shader_for_"
                    + pass.getName()));

            if (geomShader != null) {
                builder.attachShader(geomShader);
            }

            return builder.attachShader(vertShader)
                    .attachShader(fragShader)
                    .bindAttribute("iris_Pos", ChunkShaderBindingPoints.POSITION)
                    .bindAttribute("iris_Color", ChunkShaderBindingPoints.COLOR)
                    .bindAttribute("iris_TexCoord", ChunkShaderBindingPoints.TEX_COORD)
                    .bindAttribute("iris_LightCoord", ChunkShaderBindingPoints.LIGHT_COORD)
                    .bindAttribute("iris_Normal", IrisChunkShaderBindingPoints.NORMAL)
                    .bindAttribute("at_tangent", IrisChunkShaderBindingPoints.TANGENT)
                    .bindAttribute("mc_midTexCoord", IrisChunkShaderBindingPoints.MID_TEX_COORD)
                    .bindAttribute("mc_Entity", IrisChunkShaderBindingPoints.BLOCK_ID)
                    .bindAttribute("at_midBlock", IrisChunkShaderBindingPoints.MID_BLOCK)
                    .bindAttribute("iris_ModelOffset", ChunkShaderBindingPoints.MODEL_OFFSET)
                    .build((program, name) -> {
                        ProgramUniforms uniforms = pipeline.initUniforms(name);
                        ProgramSamplers samplers;
                        ProgramImages images;

                        if (pass == IrisTerrainPass.SHADOW) {
                            samplers = pipeline.initShadowSamplers(name);
                            images = pipeline.initShadowImages(name);
                        } else {
                            samplers = pipeline.initTerrainSamplers(name);
                            images = pipeline.initTerrainImages(name);
                        }

                        return new IrisChunkProgram(device, program, name, uniforms, samplers, images);
                    });
        } finally {
            vertShader.delete();
            if (geomShader != null) {
                geomShader.delete();
            }
            fragShader.delete();
        }
    }

    public void createShaders(SodiumTerrainPipeline sodiumTerrainPipeline, RenderDevice device) {
        if (sodiumTerrainPipeline != null) {
            for (IrisTerrainPass pass : IrisTerrainPass.values()) {
                if (pass == IrisTerrainPass.SHADOW && !sodiumTerrainPipeline.hasShadowPass()) {
                    this.programs.put(pass, null);
                    continue;
                }

                this.programs.put(pass, createShader(device, pass, sodiumTerrainPipeline));
            }
        } else {
            this.programs.clear();
        }
    }

    @Nullable
    public ChunkProgram getProgramOverride(RenderDevice device, BlockRenderPass pass) {
        WorldRenderingPipeline worldRenderingPipeline = Iris.getPipelineManager().getPipelineNullable();
        SodiumTerrainPipeline sodiumTerrainPipeline = null;

        if (worldRenderingPipeline != null) {
            sodiumTerrainPipeline = worldRenderingPipeline.getSodiumTerrainPipeline();
        }

        if (versionCounterForSodiumShaderReload != Iris.getPipelineManager().getVersionCounterForSodiumShaderReload()) {
            versionCounterForSodiumShaderReload = Iris.getPipelineManager().getVersionCounterForSodiumShaderReload();
            deleteShaders();
            createShaders(sodiumTerrainPipeline, device);
        }

        if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
            if (sodiumTerrainPipeline != null && !sodiumTerrainPipeline.hasShadowPass()) {
                throw new IllegalStateException("Shadow program requested, but the pack does not have a shadow pass?");
            }

            return this.programs.get(IrisTerrainPass.SHADOW);
        } else {
            return this.programs.get(pass.isTranslucent() ? IrisTerrainPass.GBUFFER_TRANSLUCENT : IrisTerrainPass.GBUFFER_SOLID);
        }
    }

    public void deleteShaders() {
        for (ChunkProgram program : this.programs.values()) {
            if (program != null) {
                program.delete();
            }
        }

        this.programs.clear();
    }
}
