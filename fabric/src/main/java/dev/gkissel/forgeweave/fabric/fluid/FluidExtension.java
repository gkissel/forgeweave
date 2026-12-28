package dev.gkissel.forgeweave.fabric.fluid;

import net.minecraft.world.level.material.Fluid;

/** Added to {@code Fluid}. */
public interface FluidExtension {
    default FluidType getFluidType() {
        return FluidType.of((Fluid) this);
    }

    /** Added to {@code FluidState}. */
    interface State {
        default FluidType getFluidType() {
            return FluidType.of(((net.minecraft.world.level.material.FluidState) (Object) this).getType());
        }
    }
}
