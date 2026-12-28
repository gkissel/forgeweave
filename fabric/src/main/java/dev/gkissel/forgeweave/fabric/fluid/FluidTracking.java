package dev.gkissel.forgeweave.fabric.fluid;

import java.util.function.Predicate;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.level.material.Fluid;

/**
 * Added to {@code EntityFluidInteraction}, which measures every fluid an entity is in. The game only asks it
 * about water and lava, by tag; this asks about any.
 */
public interface FluidTracking {
    /** How far up the entity a fluid that passes {@code which} reaches. */
    default double heightOf(Predicate<Fluid> which) {
        double height = 0;
        for (EntityFluidInteraction.Tracker tracker : ((EntityFluidInteraction) this).fluidTrackers) {
            if (tracker.height > height && which.test(tracker.fluidType.value())) {
                height = tracker.height;
            }
        }
        return height;
    }

    default double getFluidHeight(FluidType type) {
        return heightOf(fluid -> fluid.getFluidType() == type);
    }

    default boolean isInFluid(FluidType type) {
        return getFluidHeight(type) > 0;
    }

    /** Whether the entity's eyes are in one of our fluids that passes {@code which}. */
    default boolean isEyeInOurs(Predicate<FluidType> which) {
        for (EntityFluidInteraction.Tracker tracker : ((EntityFluidInteraction) this).fluidTrackers) {
            if (tracker.eyesInside && tracker.fluidType.value() instanceof BaseFlowingFluid ours && which.test(ours.type())) {
                return true;
            }
        }
        return false;
    }

    /** Added to {@code Entity}. */
    interface Of {
        default double getFluidTypeHeight(FluidType type) {
            return ((Entity) this).fluidInteraction.getFluidHeight(type);
        }

        default boolean isInFluidType(FluidType type) {
            return getFluidTypeHeight(type) > 0;
        }

        /** How far up the entity our own fluids reach, which the game takes for neither water nor lava. */
        default double smelteryFluidHeight() {
            return ((Entity) this).fluidInteraction.heightOf(fluid -> fluid instanceof BaseFlowingFluid);
        }

        default boolean isInSmelteryFluid() {
            return smelteryFluidHeight() > 0;
        }

        default boolean isInSwimmableFluid() {
            return ((Entity) this).fluidInteraction.heightOf(
                    fluid -> fluid instanceof BaseFlowingFluid ours && ours.type().canSwim()) > 0;
        }

        default boolean isEyeInSwimmableFluid() {
            return ((Entity) this).fluidInteraction.isEyeInOurs(FluidType::canSwim);
        }
    }
}
