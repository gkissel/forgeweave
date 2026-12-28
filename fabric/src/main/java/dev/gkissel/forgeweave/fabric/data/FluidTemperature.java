package dev.gkissel.forgeweave.fabric.data;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;

/** How hot a fluid is. */
public record FluidTemperature(int kelvin) {
    public static final int WATER_TEMPERATURE = FluidConstants.WATER_TEMPERATURE;
    public static final int LAVA_TEMPERATURE = FluidConstants.LAVA_TEMPERATURE;
}
