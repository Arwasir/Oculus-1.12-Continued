package net.coderbot.iris.mixin.shadows;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectList;
import net.coderbot.iris.shadows.CullingDataCache;
import net.minecraft.client.renderer.RenderGlobal;
import org.spongepowered.asm.mixin.*;

import java.util.List;

@Mixin(RenderGlobal.class)
public class MixinLevelRenderer implements CullingDataCache {
    @Shadow
    @Final
    @Mutable
    private List renderInfos;

    @Unique
    private List savedRenderChunks = new ObjectArrayList(69696);

    @Shadow
    private boolean displayListEntitiesDirty;

    @Unique
    private boolean savedNeedsTerrainUpdate;

    @Shadow
    private int cloudTickCounter;

    @Unique
    private int savedCloudTickCounter;

    @Override
    public void saveState() {
        swap();
    }

    @Override
    public void restoreState() {
        swap();
    }

    @Unique
    private void swap() {
        List tmpList = renderInfos;
        renderInfos = savedRenderChunks;
        savedRenderChunks = tmpList;

        boolean tmpBool = displayListEntitiesDirty;
        displayListEntitiesDirty = savedNeedsTerrainUpdate;
        savedNeedsTerrainUpdate = tmpBool;

        int tmpInt = cloudTickCounter;
        cloudTickCounter = savedCloudTickCounter;
        savedCloudTickCounter = tmpInt;
    }
}
