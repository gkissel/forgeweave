package dev.gkissel.forgeweave.jei;

import net.minecraft.world.level.material.Fluid;

import mezz.jei.api.ingredients.IIngredientTypeWithSubtypes;
import mezz.jei.api.neoforge.NeoForgeTypes;

import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Fluids in JEI's own terms, which are not the same on both loaders. The Fabric module has its own version
 * of this file.
 */
final class JeiFluids {
    static final IIngredientTypeWithSubtypes<Fluid, FluidStack> TYPE = NeoForgeTypes.FLUID_STACK;

    static FluidStack of(FluidStack fluid) {
        return fluid;
    }

    /** An amount in JEI's unit. */
    static long amount(int millibuckets) {
        return millibuckets;
    }

    private JeiFluids() {}
}
