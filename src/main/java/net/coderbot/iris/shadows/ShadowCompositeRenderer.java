package net.coderbot.iris.shadows;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gl.framebuffer.GlFramebuffer;
import net.coderbot.iris.gl.image.GlImage;
import net.coderbot.iris.gl.program.ComputeProgram;
import net.coderbot.iris.gl.program.Program;
import net.coderbot.iris.gl.program.ProgramBuilder;
import net.coderbot.iris.gl.program.ProgramSamplers;
import net.coderbot.iris.gl.program.ProgramUniforms;
import net.coderbot.iris.pipeline.PatchedShaderPrinter;
import net.coderbot.iris.pipeline.transform.PatchShaderType;
import net.coderbot.iris.pipeline.transform.TransformPatcher;
import net.coderbot.iris.postprocess.FullScreenQuadRenderer;
import net.coderbot.iris.rendertarget.RenderTarget;
import net.coderbot.iris.samplers.IrisImages;
import net.coderbot.iris.samplers.IrisSamplers;
import net.coderbot.iris.shaderpack.ComputeSource;
import net.coderbot.iris.shaderpack.PackDirectives;
import net.coderbot.iris.shaderpack.ProgramDirectives;
import net.coderbot.iris.shaderpack.ProgramSource;
import net.coderbot.iris.uniforms.CommonUniforms;
import net.coderbot.iris.uniforms.FrameUpdateNotifier;
import net.coderbot.iris.uniforms.custom.CustomUniforms;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.IntSupplier;

/**
 * Port of modern Oculus' {@code shadows/ShadowCompositeRenderer}.
 *
 * <p>Runs the {@code shadowcomp} programs after the shadow map has been rendered and before the
 * main pass samples it. Unlike the screen-space composite chain these programs do not read or
 * write {@code colortex*} / {@code depthtex*}: they read the shadow targets themselves and write
 * back into the shadow color buffers, so the samplers and images installed here are the shadow
 * ones only.
 *
 * <p>This is the 1.12.2 port's first {@code shadowcomp} implementation; the code previously only
 * parsed the programs ({@link net.coderbot.iris.shaderpack.ProgramSet#getShadowComposite()}) and
 * never created or dispatched them.
 */
public class ShadowCompositeRenderer {
    private final ShadowRenderTargets renderTargets;
    private final ImmutableList<Pass> passes;
    private final IntSupplier noiseTexture;
    private final FrameUpdateNotifier updateNotifier;
    private final Object2ObjectMap<String, IntSupplier> customTextureIds;
    private final Set<GlImage> customImages;
    private final ImmutableSet<Integer> flippedAtLeastOnceFinal;
    private final CustomUniforms customUniforms;

    public ShadowCompositeRenderer(PackDirectives packDirectives, ProgramSource[] sources, ComputeSource[][] computes,
                                   ShadowRenderTargets renderTargets, IntSupplier noiseTexture, FrameUpdateNotifier updateNotifier,
                                   Object2ObjectMap<String, IntSupplier> customTextureIds, Set<GlImage> customImages,
                                   ImmutableMap<Integer, Boolean> explicitPreFlips,
                                   CustomUniforms customUniforms) {
        this.noiseTexture = noiseTexture;
        this.updateNotifier = updateNotifier;
        this.renderTargets = renderTargets;
        this.customTextureIds = customTextureIds;
        this.customImages = customImages;
        this.customUniforms = customUniforms;

        final ImmutableList.Builder<Pass> passes = ImmutableList.builder();
        final ImmutableSet.Builder<Integer> flippedAtLeastOnce = new ImmutableSet.Builder<>();

        explicitPreFlips.forEach((buffer, shouldFlip) -> {
            if (shouldFlip) {
                renderTargets.flip(buffer);
                // NB: Flipping shadowcomp_pre does NOT set the "flippedAtLeastOnce" flag, matching
                // the screen-space composite chain.
            }
        });

        for (int i = 0; i < sources.length; i++) {
            ProgramSource source = sources[i];

            ImmutableSet<Integer> flipped = renderTargets.snapshot();
            ImmutableSet<Integer> flippedAtLeastOnceSnapshot = flippedAtLeastOnce.build();

            if (source == null || !source.isValid()) {
                if (computes[i] != null) {
                    ComputeOnlyPass pass = new ComputeOnlyPass();
                    pass.computes = createComputes(computes[i], flipped, flippedAtLeastOnceSnapshot);
                    passes.add(pass);
                }
                continue;
            }

            Pass pass = new Pass();
            ProgramDirectives directives = source.getDirectives();

            pass.program = createProgram(source, flipped, flippedAtLeastOnceSnapshot);
            pass.computes = createComputes(computes[i], flipped, flippedAtLeastOnceSnapshot);

            // Shadow composite programs are fullscreen passes with no DRAWBUFFERS directive in most
            // packs; modern Oculus defaults those to both shadow color buffers, not to {0}.
            int[] drawBuffers = directives.hasUnknownDrawBuffers() ? new int[]{0, 1} : directives.getDrawBuffers();

            GlFramebuffer framebuffer = renderTargets.createColorFramebuffer(flipped, drawBuffers);

            pass.stageReadsFromAlt = flipped;
            pass.framebuffer = framebuffer;
            pass.viewportScale = directives.getViewportScale();
            pass.mipmappedBuffers = directives.getMipmappedBuffers();
            pass.flippedAtLeastOnce = flippedAtLeastOnceSnapshot;

            passes.add(pass);

            ImmutableMap<Integer, Boolean> explicitFlips = directives.getExplicitFlips();

            for (int buffer : drawBuffers) {
                // Compare with boxed Boolean objects to avoid NPEs, as in CompositeRenderer.
                if (explicitFlips.get(buffer) == Boolean.FALSE) {
                    continue;
                }

                renderTargets.flip(buffer);
                flippedAtLeastOnce.add(buffer);
            }

            explicitFlips.forEach((buffer, shouldFlip) -> {
                if (shouldFlip) {
                    renderTargets.flip(buffer);
                    flippedAtLeastOnce.add(buffer);
                }
            });
        }

        this.passes = passes.build();
        this.flippedAtLeastOnceFinal = flippedAtLeastOnce.build();

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, 0);
    }

    private static void setupMipmapping(RenderTarget target, boolean readFromAlt) {
        int texture = readFromAlt ? target.getAltTexture() : target.getMainTexture();

        IrisRenderSystem.generateMipmaps(texture, GL11.GL_TEXTURE_2D);

        int filter = GL11.GL_LINEAR_MIPMAP_LINEAR;
        if (target.getInternalFormat().getPixelFormat().isInteger()) {
            filter = GL11.GL_NEAREST_MIPMAP_NEAREST;
        }

        IrisRenderSystem.texParameteri(texture, GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
    }

    private static void resetRenderTarget(RenderTarget target) {
        int filter = GL11.GL_LINEAR;

        if (target.getInternalFormat().getPixelFormat().isInteger()) {
            filter = GL11.GL_NEAREST;
        }

        IrisRenderSystem.texParameteri(target.getMainTexture(), GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
        IrisRenderSystem.texParameteri(target.getAltTexture(), GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
    }

    public ImmutableSet<Integer> getFlippedAtLeastOnceFinal() {
        return this.flippedAtLeastOnceFinal;
    }

    public int getPassCount() {
        return this.passes.size();
    }

    public void renderAll() {
        // Nothing to do for packs without shadowcomp programs. This also avoids unbinding every
        // texture unit during the shadow pass for those packs.
        if (passes.isEmpty()) {
            return;
        }

        GlStateManager.disableBlend();
        GlStateManager.disableAlpha();

        FullScreenQuadRenderer.INSTANCE.begin();

        for (Pass renderPass : passes) {
            boolean ranCompute = false;

            for (ComputeProgram computeProgram : renderPass.computes) {
                if (computeProgram != null) {
                    ranCompute = true;
                    customUniforms.push(computeProgram);

                    net.minecraft.client.shader.Framebuffer main = Minecraft.getMinecraft().getFramebuffer();
                    computeProgram.dispatch(main.framebufferWidth, main.framebufferHeight);
                }
            }

            if (ranCompute) {
                // Image + texture-fetch barriers, matching CompositeRenderer (no SSBO in 1.12.2).
                IrisRenderSystem.memoryBarrier(40);
            }

            Program.unbind();

            if (renderPass instanceof ComputeOnlyPass) {
                continue;
            }

            if (!renderPass.mipmappedBuffers.isEmpty()) {
                GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);

                for (int index : renderPass.mipmappedBuffers) {
                    setupMipmapping(renderTargets.get(index), renderPass.stageReadsFromAlt.contains(index));
                }
            }

            // Shadow composite passes always cover the full shadow map; the shadow map is square,
            // so both dimensions use the shadow resolution.
            int scaledSize = (int) (renderTargets.getResolution() * renderPass.viewportScale);
            GlStateManager.viewport(0, 0, scaledSize, scaledSize);

            renderPass.framebuffer.bind();
            renderPass.program.use();
            customUniforms.push(renderPass.program);

            FullScreenQuadRenderer.INSTANCE.renderQuad();
        }

        FullScreenQuadRenderer.end();

        ProgramUniforms.clearActiveUniforms();
        ProgramSamplers.clearActiveSamplers();
        GL20.glUseProgram(0);

        for (int i = 0; i < renderTargets.getRenderTargetCount(); i++) {
            if (renderTargets.get(i) != null) {
                resetRenderTarget(renderTargets.get(i));
            }
        }

        // Unbinding every texture unit is required for clean shaderpack reloading and is the
        // existing convention for fullscreen passes in this port (see CompositeRenderer).
        for (int i = 0; i < net.coderbot.iris.gl.sampler.SamplerLimits.get().getMaxTextureUnits(); i++) {
            GlStateManager.setActiveTexture(GL13.GL_TEXTURE0 + i);
            GlStateManager.bindTexture(0);
        }

        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
    }

    private Program createProgram(ProgramSource source, ImmutableSet<Integer> flipped, ImmutableSet<Integer> flippedAtLeastOnceSnapshot) {
        String rawVertex = source.getVertexSource().orElseThrow(NullPointerException::new);
        String rawGeometry = source.getGeometrySource().orElse(null);
        String rawFragment = source.getFragmentSource().orElseThrow(NullPointerException::new);

        Map<PatchShaderType, String> transformed = TransformPatcher.patchComposite(rawVertex, rawGeometry, rawFragment);
        String vertex = transformed.get(PatchShaderType.VERTEX);
        String geometry = transformed.get(PatchShaderType.GEOMETRY);
        String fragment = transformed.get(PatchShaderType.FRAGMENT);
        PatchedShaderPrinter.debugPatchedShaders(source.getName(), vertex, geometry, fragment);

        Objects.requireNonNull(flipped);
        ProgramBuilder builder;

        try {
            builder = ProgramBuilder.begin(source.getName(), vertex, geometry, fragment,
                    IrisSamplers.COMPOSITE_RESERVED_TEXTURE_UNITS);
        } catch (RuntimeException e) {
            throw new RuntimeException("Shader compilation failed!", e);
        }

        ProgramSamplers.CustomTextureSamplerInterceptor customTextureSamplerInterceptor =
                ProgramSamplers.customTextureSamplerInterceptor(builder, customTextureIds, flippedAtLeastOnceSnapshot);

        CommonUniforms.addCommonUniforms(builder, source.getParent().getPack().getIdMap(),
                source.getParent().getPackDirectives(), updateNotifier);

        IrisSamplers.addNoiseSampler(customTextureSamplerInterceptor, noiseTexture);

        if (IrisSamplers.hasShadowSamplers(customTextureSamplerInterceptor)) {
            IrisSamplers.addShadowSamplers(customTextureSamplerInterceptor, renderTargets);
            IrisImages.addShadowColorImages(builder, renderTargets);
        }

        IrisImages.addCustomImages(builder, customImages);
        IrisImages.addCustomSamplers(builder, customImages);

        customUniforms.assignTo(builder);
        Program program = builder.build();
        customUniforms.mapholderToPass(builder, program);
        return program;
    }

    private ComputeProgram[] createComputes(ComputeSource[] compute, ImmutableSet<Integer> flipped, ImmutableSet<Integer> flippedAtLeastOnceSnapshot) {
        ComputeProgram[] programs = new ComputeProgram[compute.length];

        for (int i = 0; i < programs.length; i++) {
            ComputeSource source = compute[i];

            if (source == null || !source.getSource().isPresent()) {
                continue;
            }

            Objects.requireNonNull(flipped);
            ProgramBuilder builder;

            try {
                builder = ProgramBuilder.beginCompute(source.getName(), source.getSource().orElse(null),
                        IrisSamplers.COMPOSITE_RESERVED_TEXTURE_UNITS);
            } catch (RuntimeException e) {
                throw new RuntimeException("Shader compilation failed!", e);
            }

            ProgramSamplers.CustomTextureSamplerInterceptor customTextureSamplerInterceptor =
                    ProgramSamplers.customTextureSamplerInterceptor(builder, customTextureIds, flippedAtLeastOnceSnapshot);

            CommonUniforms.addCommonUniforms(builder, source.getParent().getPack().getIdMap(),
                    source.getParent().getPackDirectives(), updateNotifier);

            IrisSamplers.addNoiseSampler(customTextureSamplerInterceptor, noiseTexture);

            if (IrisSamplers.hasShadowSamplers(customTextureSamplerInterceptor)) {
                IrisSamplers.addShadowSamplers(customTextureSamplerInterceptor, renderTargets);
                IrisImages.addShadowColorImages(builder, renderTargets);
            }

            IrisImages.addCustomImages(builder, customImages);
            IrisImages.addCustomSamplers(builder, customImages);

            customUniforms.assignTo(builder);
            programs[i] = builder.buildCompute();
            customUniforms.mapholderToPass(builder, programs[i]);

            programs[i].setWorkGroupInfo(source.getWorkGroupRelative(), source.getWorkGroups());
        }

        return programs;
    }

    public void destroy() {
        for (Pass renderPass : passes) {
            renderPass.destroy();
        }
    }

    private static class Pass {
        Program program;
        ComputeProgram[] computes;
        GlFramebuffer framebuffer;
        ImmutableSet<Integer> flippedAtLeastOnce;
        ImmutableSet<Integer> stageReadsFromAlt;
        ImmutableSet<Integer> mipmappedBuffers;
        float viewportScale;

        protected void destroy() {
            if (this.program != null) {
                this.program.destroy();
            }

            for (ComputeProgram compute : this.computes) {
                if (compute != null) {
                    compute.destroy();
                }
            }
        }
    }

    private static class ComputeOnlyPass extends Pass {
        @Override
        protected void destroy() {
            // No regular program exists for this pass; calling program.destroy() would NPE.
            for (ComputeProgram compute : this.computes) {
                if (compute != null) {
                    compute.destroy();
                }
            }
        }
    }
}
