package net.coderbot.batchedentityrendering.mixin;

import net.coderbot.batchedentityrendering.impl.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.client.renderer.RenderHelper", remap = false)
public class MixinRenderBuffers implements RenderBuffersExt, MemoryTrackingRenderBuffers, DrawCallTrackingRenderBuffers {
    @Unique
    private final FullyBufferedMultiBufferSource buffered = new FullyBufferedMultiBufferSource();
    @Unique
    private final OutlineBufferSource outlineBufferSource = new OutlineBufferSource(buffered);
    @Unique
    private int begins = 0;
    @Unique
    private int maxBegins = 0;

    @Override
    public void beginLevelRendering() {
        if (begins == 0) {
            buffered.assertWrapStackEmpty();
        }
        begins += 1;
        maxBegins = Math.max(begins, maxBegins);
    }

    @Override
    public void endLevelRendering() {
        begins -= 1;
        if (begins == 0) {
            buffered.assertWrapStackEmpty();
        }
    }

    @Override
    public int getEntityBufferAllocatedSize() {
        return ((MemoryTrackingBuffer) buffered).getAllocatedSize();
    }

    @Override
    public int getMiscBufferAllocatedSize() {
        return 0;
    }

    @Override
    public int getMaxBegins() {
        return maxBegins;
    }

    @Override
    public int getDrawCalls() {
        return buffered.getDrawCalls();
    }

    @Override
    public int getRenderTypes() {
        return buffered.getRenderTypes();
    }

    @Override
    public void resetDrawCounts() {
        buffered.resetDrawCalls();
    }
}
