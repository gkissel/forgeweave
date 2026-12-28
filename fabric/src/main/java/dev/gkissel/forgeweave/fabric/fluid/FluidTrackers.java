package dev.gkissel.forgeweave.fabric.fluid;

import java.util.Map;

import net.minecraft.world.entity.EntityFluidInteraction;

/** What an entity's fluid tracking knows about our fluids. */
public interface FluidTrackers {
    Map<FluidType, EntityFluidInteraction.Tracker> forgeweave$trackers();
}
