package dev.gkissel.forgeweave.fabric.world;

import net.minecraft.world.level.biome.Biome;

/** Added to {@code Biome}. */
public interface BiomeExtension {
    /** The climate after datapacks and mods had their say, which on Fabric is the biome's own. */
    default Biome.ClimateSettings getModifiedClimateSettings() {
        return ((Biome) this).climateSettings;
    }
}
