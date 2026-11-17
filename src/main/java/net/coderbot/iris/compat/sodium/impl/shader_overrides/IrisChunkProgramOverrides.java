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

    // PERMANENT (verdict 2026-09-10, ex-TEMPORARY; restored 2026-09-25, re-restored
    // 2026-09-26 after the block vanished from the workdir a second time): route
    // SOLID clip through Relictium's own u_ModelViewProjectionMatrix. The V-chain
    // alternative (proj * gbufferModelView * pair) double-counts the camera for our
    // player-relative vertices; the fork formula is vanilla-proven every frame.
    // WITHOUT this block the vertex falls back to the V-chain form proven unusable
    // at runtime 2026-09-06 (total clip, zero fragments). DO NOT REMOVE.
    private static final boolean EXPERIMENT_FORK_CLIP = true;

    // TEMPORARY build stamp (one-shot per JVM run): identifies EXACTLY which
    // experiment flags this build carries. MUST be extended on every behavior
    // change (lessons 2026-09-08, 2026-09-13: builds indistinguishable in-log).
    static {
        Iris.logger.info("[BUILDSTAMP] forkclip={} debugview={}",
                EXPERIMENT_FORK_CLIP,
                Iris.getIrisConfig() == null ? "cfg-null" : Iris.getIrisConfig().getDebugTerrainView());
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

        // PERMANENT (verdict 2026-09-10, re-restored 2026-09-26): force the SOLID
        // vertex clip through Relictium's own u_ModelViewProjectionMatrix
        // (ActiveRenderInfo-fed, always correct — vanilla proves it every frame)
        // instead of the gbufferModelView pair chain. Same inputs (pos/scale/
        // offset), same varyings, same fragment. Bilateral kill RESOLVED 2026-09-06:
        // red/visible terrain landed -> the V-chain was the problem, fork formula
        // is the fix.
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

        // Two modes (re-restored 2026-09-26):
        //   "solid" — DECISIVE PROBE, pack-independent. Injects a constant magenta
        //     write at the very START of main() and returns: depends on NO pack
        //     variable, NO store statement and NO lighting math.
        //   "normals" — replaces the final gl_FragData[0] store with DoLighting's
        //     normalM. Pack-specific (needs "gl_FragData[0] = color;" in main).
        // Applied to GBUFFER_SOLID only.
        //
        // MUST hook the store in main(), NOT a line inside DoLighting(): that
        // function returns void, so a trailing "return;" exits only DoLighting
        // and main() then overwrites gl_FragData[0] (2026-09-22: this exact bug
        // made every FINALVIEW/DEBUGVIEW probe a silent no-op while logging success).
        String debugView = Iris.getIrisConfig() == null ? "off"
                : Iris.getIrisConfig().getDebugTerrainView();
        if (pass == IrisTerrainPass.GBUFFER_SOLID && !"off".equalsIgnoreCase(debugView)) {
            if ("solid".equalsIgnoreCase(debugView)) {
                java.util.regex.Matcher mainMatcher = java.util.regex.Pattern
                        .compile("void\\s+main\\s*\\(\\s*(?:void)?\\s*\\)\\s*\\{")
                        .matcher(source);
                if (mainMatcher.find()) {
                    source = mainMatcher.replaceFirst(mainMatcher.group() + "\n    gl_FragData[0] = vec4(1.0, 0.0, 1.0, 1.0); return;\n");
                    Iris.logger.info("[DEBUGVIEW] solid view active on GBUFFER_SOLID");
                } else {
                    Iris.logger.warn("[DEBUGVIEW] solid view requested but main() not found; rendering normally");
                }
            } else {
                java.util.regex.Matcher storeMatcher = java.util.regex.Pattern
                        .compile("gl_FragData\\s*\\[\\s*0\\s*\\]\\s*=\\s*color\\s*;")
                        .matcher(source);
                // BISECT 2026-10-05: show the RAW vertex normal (`normal`), NOT the
                // post-DoLighting `normalM`. With the `normals`-texture feed fixed
                // (flat, PBRBIND-proven) Unbound still shows black — so either the
                // vertex normal itself is bad (attribute/matrix) or DoLighting mangles
                // it (bump/TBN/inverse/NaN). KILLER: COLORS here = vertex path fine,
                // mangle is inside DoLighting; BLACK here = `normal` varying itself
                // is broken (iris_Normal attribute or iris_NormalMatrix upload).
                if (storeMatcher.find()) {
                    source = storeMatcher.replaceAll("gl_FragData[0] = vec4(normal * 0.5 + 0.5, 1.0);");
                    Iris.logger.info("[DEBUGVIEW] normals(raw) view active on GBUFFER_SOLID");
                } else {
                    Iris.logger.warn("[DEBUGVIEW] normals view requested but store anchor not found; rendering normally");
                }
            }
        }

        // TEMPORARY probe (2026-09-26, cleanup with the Sildur's-dark investigation):
        // Sildur's packs show shaded-DARK terrain while [DEBUGVIEW] solid-active is
        // logged and Complementary shows magenta in the same session. Dump the FINAL
        // post-override solid fragment source so we can see whether the magenta
        // landed in the real main() or in a comment/dead copy. One file per reload,
        // user-paced, no throttle needed. KILLER: magenta at real main() start =>
        // override program is correct and the dark pixels come from another path;
        // magenta missing/misplaced => fix the injection anchor.
        if (pass == IrisTerrainPass.GBUFFER_SOLID) {
            try {
                java.nio.file.Path out = net.minecraft.client.Minecraft.getMinecraft().gameDir.toPath()
                        .resolve("patched_shaders/9xx_debug_final_solid.fsh");
                java.nio.file.Files.write(out,
                        source.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("void\\s+main\\s*\\([^)]*\\)\\s*\\{[^\\{]{0,300}")
                        .matcher(source);
                if (m.find()) {
                    Iris.logger.info("[SOLIDUMP] wrote {} chars, main head: {}", source.length(),
                            m.group().replace('\n', '|'));
                } else {
                    Iris.logger.info("[SOLIDUMP] wrote {} chars, NO main() found", source.length());
                }
            } catch (Exception e) {
                Iris.logger.warn("[SOLIDUMP] dump failed: {}", e.toString());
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

            ChunkProgram builtProgram = builder.attachShader(vertShader)
                    .attachShader(fragShader)
                    .bindAttribute("iris_Pos", ChunkShaderBindingPoints.POSITION)
                    .bindAttribute("iris_Color", ChunkShaderBindingPoints.COLOR)
                    .bindAttribute("iris_TexCoord", ChunkShaderBindingPoints.TEX_COORD)
                    .bindAttribute("iris_LightCoord", ChunkShaderBindingPoints.LIGHT_COORD)
                    // The chunk model offset is not a per-vertex attribute: the multidraw backend feeds
                    // it per draw as a generic attribute at ChunkShaderBindingPoints.MODEL_OFFSET
                    // (MultidrawChunkRenderBackend.createRegionTessellation binds the per-draw uniform
                    // buffer to that point). The shader declares it as `attribute vec4 iris_ModelOffset`
                    // (SodiumTerrainTransformer), so the link has to place it on that exact index.
                    //
                    // Leaving this to the driver is a real defect: with the port's eight explicit
                    // bindings, MODEL_OFFSET (4) is the only free low slot, but the linker is not
                    // obliged to pick it. Measured in-client 2026-11-14: BSL's shadow chunk programs
                    // linked `iris_ModelOffset` to 3 -- LIGHT_COORD -- so the shadow pass offset every
                    // chunk by its lightmap u/v instead of its world position. The terrain programs of
                    // the same pack happened to link it to 4, which is why the world looked correct and
                    // only the shadow map was destroyed. Complementary got 4 in both passes by luck.
                    .bindAttribute("iris_ModelOffset", ChunkShaderBindingPoints.MODEL_OFFSET)
                    .bindAttribute("iris_Normal", IrisChunkShaderBindingPoints.NORMAL)
                    .bindAttribute("at_tangent", IrisChunkShaderBindingPoints.TANGENT)
                    .bindAttribute("mc_midTexCoord", IrisChunkShaderBindingPoints.MID_TEX_COORD)
                    .bindAttribute("mc_Entity", IrisChunkShaderBindingPoints.BLOCK_ID)
                    .bindAttribute("at_midBlock", IrisChunkShaderBindingPoints.MID_BLOCK)
                    .build((program, name) -> {
                        // Keep the builder as the custom-uniform holder key: locations are assigned
                        // on it here, then re-keyed to the IrisChunkProgram once it exists.
                        ProgramUniforms.Builder uniformBuilder = pipeline.initUniforms(name);
                        ProgramSamplers samplers;
                        ProgramImages images;

                        if (pass == IrisTerrainPass.SHADOW) {
                            samplers = pipeline.initShadowSamplers(name);
                            images = pipeline.initShadowImages(name);
                        } else {
                            samplers = pipeline.initTerrainSamplers(name);
                            images = pipeline.initTerrainImages(name);
                        }

                        IrisChunkProgram chunkProgram = new IrisChunkProgram(device, program, name,
                                uniformBuilder.buildUniforms(), samplers, images, pipeline.getCustomUniforms());
                        pipeline.getCustomUniforms().mapholderToPass(uniformBuilder, chunkProgram);
                        return chunkProgram;
                    });

            // TEMPORARY probe (2026-10-08, remove with the terrain-normal verdict):
            // NORMAL FEED proved CPU-side normals sane, TERRAIN FEED proved
            // override+XHFP+extended+det=1, yet the shader reads zero normals.
            // Reads back the LINKED locations. KILLER: iris_Normal==5 =>
            // program side fine, VAO pointer guilty; anything else => our
            // bindAttribute did not take effect and the attribute floats
            // unbound (reads 0,0,0,1 => normalize(0) => black/NaN).
            try {
                int locN = org.lwjgl.opengl.GL20.glGetAttribLocation(builtProgram.handle(), "iris_Normal");
                int locP = org.lwjgl.opengl.GL20.glGetAttribLocation(builtProgram.handle(), "iris_Pos");
                int locT = org.lwjgl.opengl.GL20.glGetAttribLocation(builtProgram.handle(), "at_tangent");
                Iris.logger.info("[ATTRIB LOC] pass={} iris_Normal={} iris_Pos={} at_tangent={} (expect 5/<pos>/6)",
                        pass, locN, locP, locT);
            } catch (Exception e) {
                Iris.logger.info("[ATTRIB LOC] pass={} query failed: {}", pass, e.toString());
            }

            return builtProgram;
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
