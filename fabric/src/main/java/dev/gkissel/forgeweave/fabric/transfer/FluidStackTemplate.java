package dev.gkissel.forgeweave.fabric.transfer;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.level.material.Fluid;

/** A {@link FluidStack} that cannot change, which {@link #create()} makes real ones from. */
public record FluidStackTemplate(Holder<Fluid> fluid, int amount, DataComponentPatch components) {
    public FluidStackTemplate(Holder<Fluid> fluid, int amount) {
        this(fluid, amount, DataComponentPatch.EMPTY);
    }

    public FluidStackTemplate(Fluid fluid, int amount) {
        this(fluid.builtInRegistryHolder(), amount);
    }

    public static FluidStackTemplate fromNonEmptyStack(FluidStack stack) {
        if (stack.isEmpty()) {
            throw new IllegalArgumentException("The stack is empty");
        }
        return new FluidStackTemplate(stack.typeHolder(), stack.getAmount(), stack.getComponentsPatch());
    }

    public FluidStack create() {
        return new FluidStack(fluid, amount, components);
    }
}
