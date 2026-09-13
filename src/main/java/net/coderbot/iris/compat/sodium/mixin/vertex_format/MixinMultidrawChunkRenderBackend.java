package net.coderbot.iris.compat.sodium.mixin.vertex_format;

import me.jellysquid.mods.sodium.client.gl.attribute.GlVertexAttributeBinding;
import me.jellysquid.mods.sodium.client.model.vertex.type.ChunkVertexType;
import me.jellysquid.mods.sodium.client.render.chunk.backends.multidraw.MultidrawChunkRenderBackend;
import me.jellysquid.mods.sodium.client.render.chunk.backends.multidraw.MultidrawGraphicsState;
import me.jellysquid.mods.sodium.client.render.chunk.shader.ChunkRenderShaderBackend;
import net.coderbot.iris.block_rendering.BlockRenderingSettings;
import net.coderbot.iris.compat.sodium.impl.IrisChunkShaderBindingPoints;
import net.coderbot.iris.compat.sodium.impl.vertex_format.IrisChunkMeshAttributes;
import org.apache.commons.lang3.ArrayUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultidrawChunkRenderBackend.class)
public abstract class MixinMultidrawChunkRenderBackend extends ChunkRenderShaderBackend<MultidrawGraphicsState> {
    public MixinMultidrawChunkRenderBackend(ChunkVertexType vertexType) {
        // make compiler happy
        super(vertexType);
    }

    @ModifyArg(method = "createRegionTessellation", remap = false,
            at = @At(value = "INVOKE",
                    target = "me/jellysquid/mods/sodium/client/gl/tessellation/TessellationBinding.<init> (" +
                            "Lme/jellysquid/mods/sodium/client/gl/buffer/GlBuffer;" +
                            "[Lme/jellysquid/mods/sodium/client/gl/attribute/GlVertexAttributeBinding;" +
                            "Z" +
                            ")V",
                    remap = false,
                    ordinal = 0))
    private GlVertexAttributeBinding[] iris$addAdditionalBindings(GlVertexAttributeBinding[] base) {
        boolean ext = BlockRenderingSettings.INSTANCE.shouldUseExtendedVertexFormat();
        return ext ? ArrayUtils.addAll(base,
                new GlVertexAttributeBinding(IrisChunkShaderBindingPoints.NORMAL,
                        vertexFormat.getAttribute(IrisChunkMeshAttributes.NORMAL)),
                new GlVertexAttributeBinding(IrisChunkShaderBindingPoints.TANGENT,
                        vertexFormat.getAttribute(IrisChunkMeshAttributes.TANGENT)),
                new GlVertexAttributeBinding(IrisChunkShaderBindingPoints.MID_TEX_COORD,
                        vertexFormat.getAttribute(IrisChunkMeshAttributes.MID_TEX_COORD)),
                new GlVertexAttributeBinding(IrisChunkShaderBindingPoints.BLOCK_ID,
                        vertexFormat.getAttribute(IrisChunkMeshAttributes.BLOCK_ID)),
                new GlVertexAttributeBinding(IrisChunkShaderBindingPoints.MID_BLOCK,
                        vertexFormat.getAttribute(IrisChunkMeshAttributes.MID_BLOCK))
        ) : base;
    }

    // TEMPORARY-DIAGNOSTIC 2026-09-13 (REVERT after verdict!): draw-time program probe.
    // WHY: [TERRAIN PROG] proves OUR program (handle 16) is bound at begin(), the
    // fragment patch is logged inserted, link is clean — yet colortex0 holds
    // textured/0.48 content instead of the patched constant. Either something
    // rebinds between begin() and the multidraw, or the draw executes elsewhere.
    // This logs CURRENT_PROGRAM + DRAW_FBO at the multidraw issuer itself, throttled
    // 1/300. Kill: drawn==16 => program 16 truly draws (rethink the constant);
    // drawn==OTHER => identify owner (stale pack? sodium default? shadow?).
    @Unique
    private static int irisDrawProgCounter = 0;

    @Inject(method = "render(Lme/jellysquid/mods/sodium/client/gl/device/CommandList;Lme/jellysquid/mods/sodium/client/render/chunk/ChunkRenderListIterator;Lme/jellysquid/mods/sodium/client/render/chunk/ChunkCameraContext;)V",
            at = @At("HEAD"), remap = false)
    private void iris$logDrawProgram(Object commandList, Object renders, Object camera, CallbackInfo ci) {
        if ((irisDrawProgCounter++ % 300) == 0) {
            try {
                int prog = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL20.GL_CURRENT_PROGRAM);
                int fb = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER_BINDING);
                int vao = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_VERTEX_ARRAY_BINDING);
                net.coderbot.iris.Probe.log("DRAWPROG", "draw prog=" + prog + " fb=" + fb + " vao=" + vao);
            } catch (Throwable t) {
                net.coderbot.iris.Probe.log("DRAWPROG", "unreadable:" + t);
            }
        }
    }
}
