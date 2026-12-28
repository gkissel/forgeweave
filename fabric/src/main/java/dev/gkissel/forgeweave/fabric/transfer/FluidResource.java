package dev.gkissel.forgeweave.fabric.transfer;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.level.material.Fluid;

import dev.gkissel.forgeweave.fabric.fluid.FluidType;

/** A fluid and its components, without an amount. */
public final class FluidResource implements Resource {
    public static final FluidResource EMPTY = new FluidResource(FluidVariant.blank());

    private final FluidVariant variant;

    private FluidResource(FluidVariant variant) {
        this.variant = variant;
    }

    public static FluidResource of(FluidVariant variant) {
        return variant.isBlank() ? EMPTY : new FluidResource(variant);
    }

    public static FluidResource of(Fluid fluid) {
        return of(FluidVariant.of(fluid));
    }

    public static FluidResource of(FluidStack stack) {
        return stack.isEmpty() ? EMPTY : of(FluidVariant.of(stack.getFluid(), stack.getComponentsPatch()));
    }

    public FluidVariant variant() {
        return variant;
    }

    @Override
    public boolean isEmpty() {
        return variant.isBlank();
    }

    public Fluid getFluid() {
        return variant.getFluid();
    }

    public FluidType getFluidType() {
        return getFluid().getFluidType();
    }

    public DataComponentPatch getComponentsPatch() {
        return variant.getComponentsPatch();
    }

    public boolean is(Fluid fluid) {
        return getFluid() == fluid;
    }

    public boolean matches(FluidStack stack) {
        return FluidStack.isSameFluidSameComponents(toStack(1), stack);
    }

    public FluidStack toStack(int amount) {
        return isEmpty() || amount <= 0 ? FluidStack.EMPTY
                : new FluidStack(getFluid().builtInRegistryHolder(), amount, getComponentsPatch());
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof FluidResource that && variant.equals(that.variant);
    }

    @Override
    public int hashCode() {
        return variant.hashCode();
    }

    @Override
    public String toString() {
        return variant.toString();
    }
}
