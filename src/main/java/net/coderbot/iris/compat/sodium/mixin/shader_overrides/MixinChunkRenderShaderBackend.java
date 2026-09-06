package net.coderbot.iris.compat.sodium.mixin.shader_overrides;

import me.jellysquid.mods.sodium.client.gl.device.RenderDevice;
import me.jellysquid.mods.sodium.client.gl.shader.GlShader;
import me.jellysquid.mods.sodium.client.gl.shader.ShaderConstants;
import me.jellysquid.mods.sodium.client.gl.shader.ShaderLoader;
import me.jellysquid.mods.sodium.client.gl.shader.ShaderType;
import me.jellysquid.mods.sodium.client.model.vertex.type.ChunkVertexType;
import me.jellysquid.mods.sodium.client.render.chunk.passes.BlockRenderPass;
import me.jellysquid.mods.sodium.client.render.chunk.shader.ChunkProgram;
import me.jellysquid.mods.sodium.client.render.chunk.shader.ChunkRenderShaderBackend;
import net.coderbot.iris.Iris;
import net.coderbot.iris.compat.sodium.impl.shader_overrides.IrisChunkProgramOverrides;
import net.coderbot.iris.compat.sodium.impl.vertex_format.IrisModelVertexFormats;
import net.coderbot.iris.gl.program.ProgramSamplers;
import net.coderbot.iris.gl.program.ProgramUniforms;
import net.coderbot.iris.pipeline.SodiumTerrainPipeline;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.coderbot.iris.shaderpack.transform.StringTransformations;
import net.coderbot.iris.shaderpack.transform.Transformations;
import net.coderbot.iris.shadows.ShadowRenderingState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.util.ResourceLocation;
import org.apache.commons.io.IOUtils;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.io.InputStream;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Mixin(value = ChunkRenderShaderBackend.class, remap = false)
public class MixinChunkRenderShaderBackend {
    @Shadow
    @Final
    protected ChunkVertexType vertexType;
    @Shadow
    protected ChunkProgram activeProgram;
    @Unique
    private IrisChunkProgramOverrides irisChunkProgramOverrides;
    @Unique
    private RenderDevice device;
    @Unique
    private ChunkProgram override;
    @Unique
    private static int irisDebugCount = 0;
    // TEMPORARY [DRAWSNAP] probe: brackets each terrain layer's draws (backend begin
    // vs backend end) with FBO + viewport + program + VAO + active unit. Kills the
    // "draws land elsewhere / viewport collapses mid-layer" family either way: identical
    // begin/end + sane values exonerate the draw bracket (leaving VBO ranges/discard);
    // any DIFF or insane value (FBO 0, viewport 0, prog 0) IS the root. Throttled ~300
    // begins (glGetInteger block reads are sync points). Listed in agent-handoff cleanup.
    @Unique
    private static int irisDrawSnapCounter = 0;
    @Unique
    private static final IntBuffer irisDrawSnapViewport = BufferUtils.createIntBuffer(16);
    @Unique
    private static String irisDrawSnapBegin = null;

    private static String getShaderPath(ResourceLocation name) {
        return String.format("/assets/%s/shaders/%s", name.getNamespace(), name.getPath());
    }

    private static String getShaderSource(String path) {
        try {
            InputStream in = ShaderLoader.class.getResourceAsStream(path);
            Throwable var2 = null;

            String var3;
            try {
                if (in == null) {
                    throw new RuntimeException("Shader not found: " + path);
                }

                var3 = IOUtils.toString(in, StandardCharsets.UTF_8);
            } catch (Throwable tr) {
                var2 = tr;
                throw tr;
            } finally {
                if (in != null) {
                    if (var2 != null) {
                        try {
                            in.close();
                        } catch (Throwable var12) {
                            var2.addSuppressed(var12);
                        }
                    } else {
                        in.close();
                    }
                }

            }

            return var3;
        } catch (IOException e) {
            throw new RuntimeException("Could not read shader sources", e);
        }
    }

    @Inject(method = "<init>", at = @At("RETURN"), remap = false, require = 1)
    private void iris$onInit(ChunkVertexType vertexType, CallbackInfo ci) {
        irisChunkProgramOverrides = new IrisChunkProgramOverrides();
    }

    @Redirect(method = "createShader", at = @At(value = "INVOKE", target = "Lme/jellysquid/mods/sodium/client/gl/shader/ShaderLoader;loadShader(Lme/jellysquid/mods/sodium/client/gl/device/RenderDevice;Lme/jellysquid/mods/sodium/client/gl/shader/ShaderType;Lnet/minecraft/util/ResourceLocation;Ljava/util/List;)Lme/jellysquid/mods/sodium/client/gl/shader/GlShader;", ordinal = 0),
            require = 1)
    private GlShader iris$redirectOriginalShader(RenderDevice device, ShaderType type, ResourceLocation name, List<String> constants) {
        if (this.vertexType == IrisModelVertexFormats.MODEL_VERTEX_XHFP) {
            String shader = getShaderSource(getShaderPath(name));
            shader = shader.replace("v_LightCoord = a_LightCoord", "v_LightCoord = (iris_LightmapTextureMatrix * vec4(a_LightCoord, 0, 1)).xy");

            StringTransformations transformations = new StringTransformations(shader);

            transformations.injectLine(Transformations.InjectionPoint.BEFORE_CODE, "mat4 iris_LightmapTextureMatrix = mat4(vec4(0.00390625, 0.0, 0.0, 0.0), vec4(0.0, 0.00390625, 0.0, 0.0), vec4(0.0, 0.0, 0.00390625, 0.0), vec4(0.03125, 0.03125, 0.03125, 1.0));");

            return new GlShader(device, type, name, transformations.toString(), ShaderConstants.fromStringList(constants));
        } else {
            return ShaderLoader.loadShader(device, type, name, constants);
        }
    }

    @Inject(method = "createShaders", at = @At("HEAD"), remap = false, require = 1)
    private void iris$onCreateShaders(RenderDevice device, CallbackInfo ci) {
        this.device = device;
        WorldRenderingPipeline worldRenderingPipeline = Iris.getPipelineManager().getPipelineNullable();
        SodiumTerrainPipeline sodiumTerrainPipeline = null;

        if (worldRenderingPipeline != null) {
            sodiumTerrainPipeline = worldRenderingPipeline.getSodiumTerrainPipeline();
        }

        irisChunkProgramOverrides.createShaders(sodiumTerrainPipeline, device);
    }

    // Relictium's ChunkRenderShaderBackend.begin(BlockRenderPass) never invokes the no-arg begin(),
    // so the upstream @Redirect on "ChunkRenderBackend;begin()V" has no candidates on the terrain path.
    // Hook the 1-arg begin directly so beginSodiumTerrainRendering() actually runs.
    @Inject(method = "begin(Lme/jellysquid/mods/sodium/client/render/chunk/passes/BlockRenderPass;)V",
            at = @At("HEAD"), remap = false, require = 1)
    private void iris$onBegin(BlockRenderPass pass, CallbackInfo ci) {
        iris$beginSodiumTerrain(pass);
    }

    @Unique
    private static String iris$snapDrawState(String pass) {
        int drawFb = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        irisDrawSnapViewport.clear();
        GL11.glGetInteger(GL11.GL_VIEWPORT, irisDrawSnapViewport);
        int prog = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int vao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE) - GL13.GL_TEXTURE0;
        return pass + " fb=" + drawFb + " vp=" + irisDrawSnapViewport.get(0) + ","
                + irisDrawSnapViewport.get(1) + "," + irisDrawSnapViewport.get(2) + ","
                + irisDrawSnapViewport.get(3) + " prog=" + prog + " vao=" + vao + " unit=" + unit;
    }

    @Unique
    private void iris$beginSodiumTerrain(BlockRenderPass pass) {
        if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
            GlStateManager.disableCull();
        }

        this.override = irisChunkProgramOverrides.getProgramOverride(device, pass);

        // TEMPORARY DEBUG: verify the override program exists and is bound for the terrain draw.
        // Logs the program NAME (not just handle): decides whether draws use OUR override
        // (sodium:chunk_shader_for_*) or fall back to something else. Red override active
        // but no red on screen + textured output = stale/vanilla program drawing.
        if (irisDebugCount < 30) {
            Iris.logger.info("[TERRAIN PROG] pass={} override={} name={} handle={}", pass, this.override,
                    this.override == null ? "null" : this.override.getName(),
                    this.override == null ? -1 : this.override.handle());
            irisDebugCount++;
        }

        // Relictium's begin(pass) binds and sets up the active program even when a pipeline is
        // active (render-logic parity with upstream Sodium), so swap activeProgram to the
        // override program here and let the backend bind it — mirroring upstream Oculus's
        // iris$applyOverride pattern. The swap is null-safe: without an override, activeProgram
        // is cleared and the backend skips the bind (a pack without a terrain shader cannot
        // render chunk terrain anyway).
        this.activeProgram = this.override;

        // TEMPORARY [DRAWSNAP] probe (see field comment): snapshot bracket start.
        if ((irisDrawSnapCounter++ % 300) == 0) {
            irisDrawSnapBegin = iris$snapDrawState(pass.toString());
        }

        Iris.getPipelineManager().getPipeline().ifPresent(WorldRenderingPipeline::beginSodiumTerrainRendering);
    }

    @Inject(method = "end", at = @At("RETURN"), require = 1)
    private void iris$onEnd(CallbackInfo ci) {
        // TEMPORARY [DRAWSNAP] probe: bracket end. A null begin means this end did not
        // pair with a sampled begin (counter phase) — skip silently to keep the tag clean.
        if (irisDrawSnapBegin != null) {
            String end = iris$snapDrawState("end");
            net.coderbot.iris.Probe.log("DRAWSNAP", "begin[" + irisDrawSnapBegin + "] end[" + end + "]");
            irisDrawSnapBegin = null;
        }
        ProgramUniforms.clearActiveUniforms();
        ProgramSamplers.clearActiveSamplers();
        Iris.getPipelineManager().getPipeline().ifPresent(WorldRenderingPipeline::endSodiumTerrainRendering);
    }

    @Inject(method = "delete", at = @At("HEAD"), remap = false, require = 1)
    private void iris$onDelete(CallbackInfo ci) {
        irisChunkProgramOverrides.deleteShaders();
    }
}
