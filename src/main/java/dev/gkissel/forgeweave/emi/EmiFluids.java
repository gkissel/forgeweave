package dev.gkissel.forgeweave.emi;

import net.minecraft.world.level.material.Fluid;

import dev.emi.emi.api.stack.EmiStack;

/**
 * Fluid amounts in EMI's unit, which is not the same on both loaders. The Fabric module has its own version of
 * this file.
 */
final class EmiFluids {
    static EmiStack of(Fluid fluid, int millibuckets) {
        return EmiStack.of(fluid, amount(millibuckets));
    }

    static long amount(int millibuckets) {
        return millibuckets;
    }

    private EmiFluids() {}
}
