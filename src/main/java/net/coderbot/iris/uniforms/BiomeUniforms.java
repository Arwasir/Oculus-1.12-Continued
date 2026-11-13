package net.coderbot.iris.uniforms;

import net.coderbot.iris.gl.uniform.UniformHolder;
import net.coderbot.iris.parsing.BiomeCategories;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.BiomeDictionary;

import static net.coderbot.iris.gl.uniform.UniformUpdateFrequency.PER_TICK;

/**
 * Port of modern Oculus' {@code BiomeUniforms}.
 *
 * <p>1.12.2 has no biome tags and no {@code Holder<Biome>}. Forge's {@link BiomeDictionary}
 * is the equivalent tag source, and {@link Biome#getIdForBiome(Biome)} is the numeric id
 * that 1.12.2 shader packs have always compared against. Missing player or biome yields the
 * same neutral values as modern Oculus (0 / 0.0), not a substitute biome.
 */
public final class BiomeUniforms {
    private static final Minecraft client = Minecraft.getMinecraft();

    private BiomeUniforms() {
        // no construction allowed
    }

    public static void addBiomeUniforms(UniformHolder uniforms) {
        uniforms
                .uniform1i(PER_TICK, "biome", BiomeUniforms::getBiomeId)
                .uniform1i(PER_TICK, "biome_category", BiomeUniforms::getBiomeCategory)
                .uniform1i(PER_TICK, "biome_precipitation", BiomeUniforms::getBiomePrecipitation)
                .uniform1f(PER_TICK, "rainfall", BiomeUniforms::getRainfall)
                .uniform1f(PER_TICK, "temperature", BiomeUniforms::getTemperature);
    }

    private static Biome getBiome() {
        EntityPlayerSP player = client.player;

        if (player == null) {
            return null;
        }

        return player.world.getBiome(player.getPosition());
    }

    private static int getBiomeId() {
        Biome biome = getBiome();

        return biome == null ? 0 : Biome.getIdForBiome(biome);
    }

    private static int getBiomeCategory() {
        Biome biome = getBiome();

        if (biome == null) {
            return BiomeCategories.PLAINS.ordinal();
        }

        return getBiomeCategory(biome).ordinal();
    }

    /**
     * Modern Oculus' first-match order, translated to 1.12.2 Forge tags. {@code SAVANNA}
     * deliberately falls through to {@code PLAINS}: modern declares the category but never
     * returns it.
     */
    private static BiomeCategories getBiomeCategory(Biome biome) {
        if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.VOID)) {
            return BiomeCategories.NONE;
        }
        if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.SNOWY)) {
            return BiomeCategories.ICY;
        }
        if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.HILLS)) {
            return BiomeCategories.EXTREME_HILLS;
        }
        if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.CONIFEROUS)) {
            return BiomeCategories.TAIGA;
        }
        if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.OCEAN)) {
            return BiomeCategories.OCEAN;
        }
        if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.JUNGLE)) {
            return BiomeCategories.JUNGLE;
        }
        if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.FOREST)) {
            return BiomeCategories.FOREST;
        }
        if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.MESA)) {
            return BiomeCategories.MESA;
        }
        if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.NETHER)) {
            return BiomeCategories.NETHER;
        }
        if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.END)) {
            return BiomeCategories.THE_END;
        }
        if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.BEACH)) {
            return BiomeCategories.BEACH;
        }
        if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.SAVANNA)) {
            return BiomeCategories.PLAINS;
        }
        if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.SANDY)) {
            return BiomeCategories.DESERT;
        }
        if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.RIVER)) {
            return BiomeCategories.RIVER;
        }
        if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.SWAMP)) {
            return BiomeCategories.SWAMP;
        }
        if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.MUSHROOM)) {
            return BiomeCategories.MUSHROOM;
        }
        if (BiomeDictionary.hasType(biome, BiomeDictionary.Type.MOUNTAIN)) {
            return BiomeCategories.MOUNTAIN;
        }

        return BiomeCategories.PLAINS;
    }

    private static int getBiomePrecipitation() {
        Biome biome = getBiome();

        if (biome == null) {
            return 0;
        }
        if (biome.isSnowyBiome()) {
            return 2;
        }

        return biome.canRain() ? 1 : 0;
    }

    private static float getRainfall() {
        Biome biome = getBiome();

        return biome == null ? 0.0F : biome.getRainfall();
    }

    private static float getTemperature() {
        Biome biome = getBiome();

        return biome == null ? 0.0F : biome.getDefaultTemperature();
    }
}
