package net.coderbot.iris.mixin.optimized_stitching;

import net.minecraft.client.renderer.texture.Stitcher;
import net.minecraft.client.renderer.texture.Stitcher.Holder;
import net.minecraft.client.renderer.texture.Stitcher.Slot;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;

@Mixin(Stitcher.class)
public class MixinStitcher {
    @Shadow
    @Final
    private List<Slot> stitchSlots;
    @Shadow
    private int currentWidth;
    @Shadow
    private int currentHeight;
    @Shadow
    @Final
    private int maxWidth;
    @Shadow
    @Final
    private int maxHeight;

    /**
     * This method is a copy of the vanilla method with the growWidth calculation rewritten.
     *
     * @author PepperCode1
     * @reason Optimize region creation to allow for a smaller atlas
     */
    @Overwrite
    private boolean expandAndAllocateSlot(Holder holder) {
        int newEffectiveWidth = MathHelper.smallestEncompassingPowerOfTwo(currentWidth + holder.getWidth());
        int newEffectiveHeight = MathHelper.smallestEncompassingPowerOfTwo(currentHeight + holder.getHeight());
        boolean canFitWidth = newEffectiveWidth <= maxWidth;
        boolean canFitHeight = newEffectiveHeight <= maxHeight;

        if (!canFitWidth && !canFitHeight) {
            return false;
        }

        // Iris start
        boolean growWidth;
        if (canFitWidth & canFitHeight) {
            int effectiveWidth = MathHelper.smallestEncompassingPowerOfTwo(currentWidth);
            int effectiveHeight = MathHelper.smallestEncompassingPowerOfTwo(currentHeight);
            boolean wouldGrowEffectiveWidth = effectiveWidth != newEffectiveWidth;
            boolean wouldGrowEffectiveHeight = effectiveHeight != newEffectiveHeight;

            if (wouldGrowEffectiveWidth) {
                if (wouldGrowEffectiveHeight && effectiveWidth <= effectiveHeight) {
                    growWidth = true;
                } else {
                    growWidth = holder.getWidth() > currentWidth;
                }
            } else {
                if (wouldGrowEffectiveHeight) {
                    growWidth = true;
                } else {
                    growWidth = effectiveWidth <= effectiveHeight;
                }
            }
        } else {
            growWidth = canFitWidth;
        }
        // Iris end

        Slot slot;
        if (growWidth) {
            if (currentHeight == 0) {
                currentHeight = holder.getHeight();
            }

            slot = new Slot(currentWidth, 0, holder.getWidth(), currentHeight);
            currentWidth += holder.getWidth();
        } else {
            slot = new Slot(0, currentHeight, currentWidth, holder.getHeight());
            currentHeight += holder.getHeight();
        }

        slot.addSlot(holder);
        stitchSlots.add(slot);
        return true;
    }
}
