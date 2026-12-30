package dev.gkissel.forgeweave.fabric.fluid;

import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

/** Added to {@code Fluid}. */
public interface FluidExtension {
    default FluidType getFluidType() {
        return FluidType.of((Fluid) this);
    }

    /** Added to {@code FluidState}. */
    interface State {
        default FluidType getFluidType() {
            return FluidType.of(((FluidState) (Object) this).getType());
        }
    }
}
