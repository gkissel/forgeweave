package dev.gkissel.forgeweave.jei;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.world.level.material.Fluid;

import mezz.jei.api.fabric.constants.FabricTypes;
import mezz.jei.api.fabric.ingredients.fluids.IJeiFluidIngredient;
import mezz.jei.api.fabric.ingredients.fluids.JeiFluidIngredient;
import mezz.jei.api.ingredients.IIngredientTypeWithSubtypes;

import dev.gkissel.forgeweave.fabric.transfer.FluidStack;
import dev.gkissel.forgeweave.fabric.transfer.StorageAdapters;

/** Fluids in JEI's own terms: on Fabric it counts droplets, and shows them as millibuckets by volume. */
final class JeiFluids {
    static final IIngredientTypeWithSubtypes<Fluid, IJeiFluidIngredient> TYPE = FabricTypes.FLUID_STACK;

    static IJeiFluidIngredient of(FluidStack fluid) {
        return new JeiFluidIngredient(FluidVariant.of(fluid.getFluid(), fluid.getComponentsPatch()), amount(fluid.getAmount()));
    }

    /** An amount in JEI's unit. */
    static long amount(int millibuckets) {
        return millibuckets * StorageAdapters.DROPLETS_PER_MB;
    }

    private JeiFluids() {}
}
