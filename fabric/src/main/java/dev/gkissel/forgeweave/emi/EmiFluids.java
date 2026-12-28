package dev.gkissel.forgeweave.emi;

import net.minecraft.world.level.material.Fluid;

import dev.emi.emi.api.stack.EmiStack;

import dev.gkissel.forgeweave.fabric.transfer.StorageAdapters;

/** Fluid amounts in EMI's unit: on Fabric it counts droplets, and shows them as millibuckets by volume. */
final class EmiFluids {
    static EmiStack of(Fluid fluid, int millibuckets) {
        return EmiStack.of(fluid, amount(millibuckets));
    }

    static long amount(int millibuckets) {
        return millibuckets * StorageAdapters.DROPLETS_PER_MB;
    }

    private EmiFluids() {}
}
