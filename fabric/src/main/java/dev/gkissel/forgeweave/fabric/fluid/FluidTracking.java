package dev.gkissel.forgeweave.fabric.fluid;

import java.util.Map;
import java.util.function.Predicate;

import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;

/**
 * Added to {@code EntityFluidInteraction}, which measures the fluids an entity is in. The game only asks it
 * about water and lava, by tag; this asks about any type of fluid.
 */
public interface FluidTracking {
    private Map<FluidType, EntityFluidInteraction.Tracker> trackers() {
        return ((FluidTrackers) this).forgeweave$trackers();
    }

    /** How far up the entity our fluids that pass {@code which} reach. */
    default double heightOfOurs(Predicate<FluidType> which) {
        double height = 0;
        for (Map.Entry<FluidType, EntityFluidInteraction.Tracker> entry : trackers().entrySet()) {
            if (entry.getValue().height > height && which.test(entry.getKey())) {
                height = entry.getValue().height;
            }
        }
        return height;
    }

    default double getFluidHeight(FluidType type) {
        EntityFluidInteraction self = (EntityFluidInteraction) this;
        return type == FluidType.WATER ? self.getFluidHeight(FluidTags.WATER)
                : type == FluidType.LAVA ? self.getFluidHeight(FluidTags.LAVA) : heightOfOurs(ours -> ours == type);
    }

    default boolean isInFluid(FluidType type) {
        return getFluidHeight(type) > 0;
    }

    /** Whether the entity's eyes are in one of our fluids that passes {@code which}. */
    default boolean isEyeInOurs(Predicate<FluidType> which) {
        for (Map.Entry<FluidType, EntityFluidInteraction.Tracker> entry : trackers().entrySet()) {
            if (entry.getValue().eyesInside && which.test(entry.getKey())) {
                return true;
            }
        }
        return false;
    }

    /** Pushes the entity along with the currents of our fluids. */
    default void applyOurCurrentsTo(Entity entity) {
        trackers().forEach((type, tracker) -> tracker.applyCurrentTo(entity, type.motionScale()));
    }

    /** Added to {@code Entity}. */
    interface Of {
        default double getFluidTypeHeight(FluidType type) {
            return ((Entity) this).fluidInteraction.getFluidHeight(type);
        }

        default double getFluidHeight(FluidType type) {
            return getFluidTypeHeight(type);
        }

        default boolean isInFluidType(FluidType type) {
            return getFluidTypeHeight(type) > 0;
        }

        /** How far up the entity our own fluids reach, which the game takes for neither water nor lava. */
        default double smelteryFluidHeight() {
            return ((Entity) this).fluidInteraction.heightOfOurs(type -> true);
        }

        default boolean isInSmelteryFluid() {
            return smelteryFluidHeight() > 0;
        }

        default boolean isInSwimmableFluid() {
            return ((Entity) this).fluidInteraction.heightOfOurs(FluidType::canSwim) > 0;
        }

        default boolean isEyeInSwimmableFluid() {
            return ((Entity) this).fluidInteraction.isEyeInOurs(FluidType::canSwim);
        }
    }
}
