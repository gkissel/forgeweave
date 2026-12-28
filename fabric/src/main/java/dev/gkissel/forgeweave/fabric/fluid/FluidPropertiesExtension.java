package dev.gkissel.forgeweave.fabric.fluid;

import java.util.function.Consumer;

import javax.annotation.Nullable;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.pathfinder.PathType;

/** Added to {@code Fluid.Properties}: the ones {@link BaseFlowingFluid} carries out itself. */
public interface FluidPropertiesExtension {
    private Fluid.Properties with(Consumer<FluidTraits> change) {
        Fluid.Properties self = (Fluid.Properties) this;
        change.accept(FluidTraits.of(self));
        return self;
    }

    default Fluid.Properties descriptionId(String key) {
        return with(traits -> traits.descriptionId = key);
    }

    default Fluid.Properties canDrown(boolean canDrown) {
        return with(traits -> traits.canDrown = canDrown);
    }

    default Fluid.Properties lightEmission(int light) {
        return with(traits -> traits.lightEmission = light);
    }

    default Fluid.Properties pathType(PathType type) {
        return with(traits -> traits.pathType = type);
    }

    /** The path type of the blocks around it. The game derives that from {@link #pathType} already. */
    default Fluid.Properties adjacentPathType(@Nullable PathType type) {
        return with(traits -> {});
    }

    default Fluid.Properties sound(SoundAction action, SoundEvent sound) {
        return with(traits -> traits.sounds.put(action, sound));
    }
}
