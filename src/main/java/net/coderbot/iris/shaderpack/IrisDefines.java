package net.coderbot.iris.shaderpack;

import com.google.common.collect.ImmutableList;
import net.coderbot.iris.parsing.BiomeCategories;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Port of modern Oculus' {@code IrisDefines}.
 *
 * <p>Biome and category identifiers are preprocessor replacements, not uniforms. Packs reference
 * {@code BIOME_SWAMP} / {@code CAT_SWAMP} inside custom-uniform expressions in
 * {@code shaders.properties}, and {@link ShaderProperties} preprocesses that file with the
 * environment defines before parsing it, so the identifier is replaced by the numeric biome id /
 * category ordinal before the expression is resolved.
 *
 * <p>Modern folds {@code StandardMacros} into {@code createIrisReplacements()}; this port's caller
 * already passes them, so only the Iris-specific replacements are produced here.
 */
public final class IrisDefines {
    /**
     * 1.12.2 registry paths whose modern name differs. Modern Iris emits the raw registry path of
     * its own version, and 1.13+ renamed these biomes; the port runs modern packs against the
     * 1.12.2 registry, so the modern names need an explicit alias. Only renames that packs
     * actually reference are listed — this is a compatibility table, not a complete rename map.
     */
    private static final String[][] BIOME_ALIASES = {
            {"SWAMP", "swampland"},
            {"SWAMP_HILLS", "mutated_swampland"},
            // 1.13+ renames of pre-1.13 registry paths. Only unambiguous pairs: mapping a
            // modern name onto the wrong biome id would silently mis-shade terrain.
            {"SNOWY_TAIGA", "taiga_cold"},
            {"SNOWY_TAIGA_HILLS", "taiga_cold_hills"},
            {"SNOWY_PLAINS", "ice_plains"},
            {"SNOWY_MOUNTAINS", "ice_mountains"},
            {"SNOWY_BEACH", "cold_beach"},
            {"STONY_SHORE", "stone_beach"},
            {"WINDSWEPT_HILLS", "extreme_hills"},
            {"WINDSWEPT_FOREST", "extreme_hills_with_trees"},
            {"WINDSWEPT_GRAVELLY_HILLS", "mutated_extreme_hills"},
            {"SPARSE_JUNGLE", "jungle_edge"},
            {"BADLANDS", "mesa"},
            {"BADLANDS_PLATEAU", "mesa_plateau"},
            {"WOODED_BADLANDS", "mesa_rock"},
            {"ERODED_BADLANDS", "mutated_mesa"},
            {"SAVANNA_PLATEAU", "savanna_rock"},
            {"SHATTERED_SAVANNA", "mutated_savanna"},
            {"SHATTERED_SAVANNA_PLATEAU", "mutated_savanna_rock"},
    };

    /**
     * The Pale Garden biome was added in 1.21.4 and cannot exist here, so its identifier resolves
     * to a value that no registered biome id can equal instead of failing to parse.
     */
    private static final String MISSING_BIOME_ID = "-1";

    private IrisDefines() {
    }

    public static ImmutableList<StringPair> createIrisReplacements() {
        List<StringPair> defines = new ArrayList<>();

        for (ResourceLocation key : ForgeRegistries.BIOMES.getKeys()) {
            Biome biome = ForgeRegistries.BIOMES.getValue(key);

            if (biome == null) {
                continue;
            }

            define(defines, "BIOME_" + key.getPath().toUpperCase(Locale.ROOT),
                    String.valueOf(Biome.getIdForBiome(biome)));
        }

        for (String[] alias : BIOME_ALIASES) {
            Biome biome = ForgeRegistries.BIOMES.getValue(new ResourceLocation(alias[1]));

            if (biome != null) {
                define(defines, "BIOME_" + alias[0], String.valueOf(Biome.getIdForBiome(biome)));
            }
        }

        define(defines, "BIOME_PALE_GARDEN", MISSING_BIOME_ID);

        for (BiomeCategories category : BiomeCategories.values()) {
            define(defines, "CAT_" + category.name(), String.valueOf(category.ordinal()));
        }

        return ImmutableList.copyOf(defines);
    }

    private static void define(List<StringPair> defines, String key, String value) {
        defines.add(new StringPair(key, value));
    }
}
