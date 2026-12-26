package dev.gkissel.forgeweave.fluid;

import java.util.OptionalInt;

import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.registries.datamaps.builtin.FluidTemperature;
import net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps;

/**
 * How hot a fluid is, in kelvin. Up to 26.3 every fluid's {@code FluidType} answered this. Since 26.4
 * other mods' fluids say it in NeoForge's {@code fluid_temperatures} data map, which only loads after
 * the datapack registries the smeltery's recipes and fuels live in.
 */
public final class FluidTemperatures {
    /** What a NeoForge fluid that did not set a temperature had. */
    private static final int DEFAULT = 300;

    /** The temperature of {@code fluid}, once the world's data has loaded. */
    public static int of(Fluid fluid) {
        return known(fluid).orElseGet(() -> {
            FluidTemperature mapped = fluid.builtInRegistryHolder().getData(NeoForgeDataMaps.FLUID_TEMPERATURES);
            return mapped == null ? DEFAULT : mapped.kelvin();
        });
    }

    /** The temperature of a fluid that has the same one in every world: Forgeweave's own, water and lava. */
    public static OptionalInt known(Fluid fluid) {
        if (fluid instanceof SmelteryFluid ours) {
            return OptionalInt.of(ours.temperature());
        }
        if (fluid == Fluids.LAVA) {
            return OptionalInt.of(FluidTemperature.LAVA_TEMPERATURE);
        }
        return fluid == Fluids.WATER ? OptionalInt.of(FluidTemperature.WATER_TEMPERATURE) : OptionalInt.empty();
    }

    private FluidTemperatures() {}
}
