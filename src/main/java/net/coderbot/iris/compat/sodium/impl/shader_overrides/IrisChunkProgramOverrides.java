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

    // PERMANENT (verdict 2026-09-10, ex-TEMPORARY): route SOLID clip through
    // Relictium's own u_ModelViewProjectionMatrix. The V-chain alternative
    // (proj * gbufferModelView * pair) double-counts the camera for our
    // player-relative vertices; the fork formula is vanilla-proven every frame.
    private static final boolean EXPERIMENT_FORK_CLIP = true;

    // TEMPORARY DEBUG (transparent-terrain hunt, 2026-09-06; REVERT after verdict!):
    // Reverted 2026-09-08 (2nd time): RED re-run PROVED color transport live
    // (vivid red reaches screen, graded to pink/white by distance) but the
    // short-circuit bypasses atlas sampling AND lighting, so real-albedo state
    // stays unverified — real textures decide next (see evidence-log).
    private static final boolean DEBUG_SOLID_RED = false;

    // TEMPORARY-DIAGNOSTIC 2026-09-13 (REVERT after verdict!): see createFragmentShader
    // GREENSTORE block. Splits "DoLighting math kills color" vs "FragData[0] never
    // reaches MAIN". BSL unaffected (different store string, logged NOT FOUND).
    // VERDICT 2026-09-13 13:20 (screenshots): terrain GREEN => routing WORKS,
    // `color` itself computes to 0. Routing/FBO/DRAWBUFFERS branch DEAD (Q1 for
    // terrain closed). Superseded by TEXELVIEW below.
    private static final boolean DEBUG_GREEN_STORE = false;

    // TEMPORARY-DIAGNOSTIC 2026-09-13 (REVERT after verdict!): insert
    // `gl_FragData[0] = vec4(color.rgb, 1.0); return;` BEFORE the DoLighting call,
    // displaying the pre-light texel (textureAF x glColor). Splits texture-fetch
    // vs light-math: LIT textures => texel path fine, kill inside DoLighting
    // (next: view finalDiffuse); BLACK => texel itself black (textureAF/LOD,
    // texCoord, atlas content on THIS pack's path — BSL uses the same transformer
    // formula, so a black texel here means pack-specific sampling, not delivery).
    // Anchor `DoLighting(color,` is unique to the call (definition is
    // `void DoLighting(`); other packs without it log NOT FOUND (self-verifying).
    // VERDICT 2026-09-13 13:28 (screenshots): террейн ТЕКСТУРНЫЙ (земля, полосы
    // dirt, факелы, стекло маяка) => тексель (textureAF x glColor) ЖИВ. Убийца
    // строго внутри DoLighting (после чтения текселя, до store). Superseded by
    // FINALVIEW below.
    private static final boolean DEBUG_TEXEL_VIEW = false;

    // TEMPORARY-DIAGNOSTIC 2026-09-13 (REVERT after verdict!): supersedes magenta.
    // WHY (MAGENTA VERDICT 14:30-14:31, Unbound+Reimagined screenshots): NO magenta
    // anywhere — terrain TEXTURED on both packs, beam pink-normal, torches/lava
    // normal. Program 16 (bound per [TERRAIN PROG], linked clean, magenta-patched)
    // does NOT paint the visible terrain. Second drawer CONFIRMED (existence).
    // This test identifies whether it is INDEPENDENT: `void main() { discard;`
    // kills ALL program-16 fragments incl. depth writes. VANISHING terrain (sky
    // through terrain-shaped holes + DEPTHCOV frac->0) => program 16 was the only
    // drawer (then the "textured" sightings need re-explaining); TEXTURED STAYS
    // (with working occlusion) => second drawer paints AND writes depth itself
    // (vanilla chunk path? stale program? — hunt it next via draw-time prog probe).
    // VERDICT 2026-09-13 14:42 (screenshots): ЗЕМЛИ НЕТ — небо, облака, парящие
    // факелы/мобы, розовый луч, хотбар. Программа 16 — ЕДИНСТВЕННЫЙ рисовальщик
    // террейна. Второй рисовальщик DEAD как гипотеза. Все «текстурные» наблюдения
    // под константными патчами — stale-билды (игра не перезапускалась: маджента
    // 14:27 не могла не показаться, если бы билд бежал). УРОК: сначала BUILDSTAMP
    // из лога, потом трактовка скринов. OFF.
    private static final boolean DEBUG_DISCARD_ALL = false;

    // TEMPORARY-DIAGNOSTIC 2026-09-13 (REVERT after verdict!): supersedes all color
    // views. WHY: uniform SET verified complete vs fork (screenBrightness,
    // eyeBrightness, rainStrength, skyColor, far, HardcodedCustom all wired;
    // matrix registered PER_FRAME). Remaining structural suspect for the WEAK
    // accumulator (0.48 gray instead of bright): iris_LightmapTextureMatrix = ZERO
    // at draw (fork documents the hazard: unwritten mat4 stays 0, no identity
    // fallback) => lmCoord=(0,0) despite the 240-force. This displays the live
    // varying: `gl_FragData[0] = vec4(lmCoord, 0.0, 1.0); return;`
    // YELLOW (1,1) => matrix+force live, lmCoord=1 (weakness is scene/shadow-side);
    // BLACK/RED (0,0)/(1,0) => lmCoord=0 => matrix zero => FIX the upload (likely
    // restores fullbright). Tests the exact 1.12.2 seam: vanilla feeds (v+8)/256
    // via fixed-function texture stack (EntityRenderer.enableLightmap), the port
    // must replace it with the uniform — a miss gives ZERO, not identity.
    // Same proven mechanism, SOLID-only, self-verifying contains-check.
    // NOTE (restart discipline): interpret screenshots ONLY after BUILDSTAMP check
    // of the running session (lesson 14:27-14:38: stale builds mimic results).
    private static final boolean DEBUG_FINAL_VIEW = true;

    // REVERTED 2026-09-11 (was TEMPORARY experiment): the void-terrain premise is
    // dead — FORKCLIP+RED proved opaque renders WITH the discard active. Meanwhile
    // the removed discard hurts: cutout foliage (leaves!) writes BLACK transparent
    // texels + DEPTH (depthMask true, blend off) = black canopy + depth-poisoned
    // background. Restoring pack-authored cutout; FORKCLIP keeps positions.
    private static final boolean EXPERIMENT_NO_DISCARD = false;

    // TEMPORARY build stamp (one-shot per JVM run): identifies EXACTLY which experiment
    // flags this build carries, ending all build-identity confusion from bare timestamps.
    // MUST be extended on every behavior change (lesson 2026-09-08: lightmap fix was
    // indistinguishable from the previous build in-log).
    static {
        Iris.logger.info("[BUILDSTAMP] forkclip={} solidred={}nodiscard={} lmmat=orig lmforce={} glcolor={} camerapos=live greenstore={} texelview={} finalview={} discardall={}",
                EXPERIMENT_FORK_CLIP, DEBUG_SOLID_RED, EXPERIMENT_NO_DISCARD,
                net.coderbot.iris.pipeline.transform.SodiumTerrainTransformer.FORCE_LMCOORD_ONE,
                net.coderbot.iris.pipeline.transform.SodiumTerrainTransformer.FORCE_GLCOLOR_ONE,
                DEBUG_GREEN_STORE, DEBUG_TEXEL_VIEW, DEBUG_FINAL_VIEW, DEBUG_DISCARD_ALL);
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

        // PERMANENT (verdict 2026-09-10): force the SOLID vertex clip through
        // Relictium's own u_ModelViewProjectionMatrix (ActiveRenderInfo-fed,
        // always correct — vanilla proves it every frame) instead of
        // the gbufferModelView pair chain. Same inputs (pos/scale/offset), same
        // varyings, same fragment. Bilateral kill RESOLVED: red/visible terrain
        // landed -> the V-chain was the problem, fork formula is the fix.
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

        // TEMPORARY-DIAGNOSTIC 2026-09-13 (REVERT after verdict!): replace the final
        // `gl_FragData[0] = color;` store with constant GREEN + return. The proven RED
        // experiment short-circuited main() start (vertex->fragment varyings never ran);
        // vertex forces (lm/glcolor) change nothing while BSL renders LIT through the
        // same engine => the Complementary kill is EITHER inside DoLighting math OR in
        // FragData[0]->MAIN routing. This splits them: GREEN on screen => routing works,
        // `color` itself computes to 0 (bisect the math next); BLACK => FragData[0]
        // never reaches MAIN (FBO/DRAWBUFFERS routing fault, color value irrelevant).
        // Contains-check + log line make it self-verifying (BSL's store is
        // `gl_FragData[0] = albedo;` => force inactive there, logged).
        if (DEBUG_DISCARD_ALL && pass == IrisTerrainPass.GBUFFER_SOLID) {
            int mainIdx = source.indexOf("void main() {");
            if (mainIdx >= 0) {
                source = source.substring(0, mainIdx) + "void main() { discard;"
                        + source.substring(mainIdx + "void main() {".length());
                Iris.logger.info("[DISCARDALL] solid terrain fragment discards everything");
            } else {
                Iris.logger.info("[DISCARDALL] main NOT FOUND, experiment inactive for this shader");
            }
        }

        if (DEBUG_FINAL_VIEW && pass == IrisTerrainPass.GBUFFER_SOLID) {
            String target = "color.rgb *= finalDiffuse;";
            if (source.contains(target)) {
                source = source.replace(target,
                        "gl_FragData[0] = vec4(lmCoord, 0.0, 1.0); return;");
                Iris.logger.info("[FINALVIEW] lmCoord output inserted");
            } else {
                Iris.logger.info("[FINALVIEW] finalDiffuse store NOT FOUND, experiment inactive for this shader");
            }
        }

        if (DEBUG_TEXEL_VIEW && pass == IrisTerrainPass.GBUFFER_SOLID) {
            String target = "DoLighting(color, shadowMult, playerPos, viewPos, lViewPos,";
            if (source.contains(target)) {
                source = source.replace(target,
                        "gl_FragData[0] = vec4(color.rgb, 1.0); return; DoLighting(color, shadowMult, playerPos, viewPos, lViewPos,");
                Iris.logger.info("[TEXELVIEW] pre-light texel output inserted before DoLighting");
            } else {
                Iris.logger.info("[TEXELVIEW] DoLighting call NOT FOUND, experiment inactive for this shader");
            }
        }

        if (DEBUG_GREEN_STORE && pass == IrisTerrainPass.GBUFFER_SOLID) {
            String target = "gl_FragData[0] = color;";
            if (source.contains(target)) {
                source = source.replace(target,
                        "gl_FragData[0] = vec4(0.0, 1.0, 0.0, 1.0); return;");
                Iris.logger.info("[GREENSTORE] final color store replaced with green");
            } else {
                Iris.logger.info("[GREENSTORE] target store NOT FOUND, experiment inactive for this shader");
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
