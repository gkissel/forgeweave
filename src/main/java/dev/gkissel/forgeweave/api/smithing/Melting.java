package dev.gkissel.forgeweave.api.smithing;

import java.util.List;

import net.neoforged.neoforge.fluids.FluidStack;

/**
 * What one item melts into in a particular smeltery.
 *
 * @param fluids      what it gives there, with the core's ore bonus. More than one for an item with a byproduct
 * @param temperature the heat it takes, on the scale of {@link SmelteryState#temperature}
 * @param hotEnough   whether the smeltery is formed and has the heat now
 */
public record Melting(List<FluidStack> fluids, int temperature, boolean hotEnough) {

    public Melting {
        fluids = List.copyOf(fluids);
    }
}
