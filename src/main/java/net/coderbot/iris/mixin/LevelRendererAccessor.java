package net.coderbot.iris.mixin;

import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.entity.RenderManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderGlobal.class)
public interface LevelRendererAccessor {
    @Accessor("renderManager")
    RenderManager getEntityRenderDispatcher();

    @Accessor("world")
    WorldClient getLevel();
}
