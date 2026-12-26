package dev.gkissel.forgeweave.data;

import java.util.concurrent.CompletableFuture;

import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;

import net.neoforged.neoforge.common.data.DataMapProvider;
import net.neoforged.neoforge.registries.datamaps.builtin.FluidTemperature;
import net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps;

import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;

/**
 * Tells other mods how hot Forgeweave's fluids are. They read it from the fluid type up to 26.3, and
 * from NeoForge's {@code fluid_temperatures} data map since. Forgeweave itself never reads these rows
 * ({@link dev.gkissel.forgeweave.fluid.FluidTemperatures}).
 */
public class ForgeweaveFluidTemperatureProvider extends DataMapProvider {
    public ForgeweaveFluidTemperatureProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider) {
        super(output, lookupProvider);
    }

    @Override
    protected void gather(HolderLookup.Provider provider) {
        var temperatures = builder(NeoForgeDataMaps.FLUID_TEMPERATURES);
        ForgeweaveFluids.all().forEach(fluid ->
                temperatures.add(fluid.still(), new FluidTemperature(fluid.temperature()), false));
    }
}
