package dev.gkissel.forgeweave.fabric.fluid;

import net.minecraft.core.Holder;
import net.minecraft.world.level.material.Fluids;

/** The types of the game's own fluids. */
public final class NeoForgeMod {
    public static final Holder<FluidType> WATER_TYPE = Holder.direct(FluidType.of(Fluids.WATER));

    private NeoForgeMod() {}
}
