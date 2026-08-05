package net.coderbot.iris.compat.sodium.mixin;

import net.minecraftforge.fml.common.Loader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Semi-critical mixin config plugin, disables mixins if Sodium isn't present,
 * since on 1.18+ we have mixins into Iris classes that crash the game instead of just
 * spamming the log if Sodium isn't present.
 */
public class IrisSodiumCompatMixinPlugin implements IMixinConfigPlugin {

    public static boolean isRubidiumLoaded;

    @Override
    public void onLoad(String mixinPackage) {
        isRubidiumLoaded = false;

        // NOTE: Loader.isModLoaded() can throw NullPointerException during the coremod phase,
        // since FML's Loader is not yet initialized. Use Class.forName as the primary check.
        // IMPORTANT: Do NOT Class.forName any class that is a mixin target (e.g. ChunkMeshAttribute),
        // as that would load the class too early and break mixin preparation.
        try {
            Class.forName("io.themade4.relictium.Relictium");
            isRubidiumLoaded = true;
        } catch (Throwable ignored) {
        }

        if (!isRubidiumLoaded) {
            try {
                isRubidiumLoaded = Loader.isModLoaded("relictium") || Loader.isModLoaded("rubidium");
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return isRubidiumLoaded;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {

    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {

    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {

    }
}
