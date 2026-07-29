package net.coderbot.iris.fantastic;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.texture.TextureManager;

public class IrisParticleRenderTypes {
    private static final VertexFormat PARTICLE_FORMAT = DefaultVertexFormats.PARTICLE_POSITION_TEX_COLOR_LMAP;

    public static final ParticleRenderType OPAQUE_TERRAIN = new ParticleRenderType() {
        public void begin(BufferBuilder bufferBuilder, TextureManager textureManager) {
            GlStateManager.disableBlend();
            GlStateManager.depthMask(true);
            GlStateManager.alphaFunc(516, 0.1F);
            textureManager.bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            bufferBuilder.begin(7, PARTICLE_FORMAT);
        }

        public void end(Tessellator tesselator) {
            tesselator.draw();
        }

        public String toString() {
            return "OPAQUE_TERRAIN_SHEET";
        }
    };
}
