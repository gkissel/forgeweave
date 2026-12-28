package dev.gkissel.forgeweave.fabric.fluid;

import net.minecraft.core.Holder;

/** The types of the game's own fluids, under the name shared code asks for them. */
public final class NeoForgeMod {
    public static final Holder<FluidType> WATER_TYPE = Holder.direct(FluidType.WATER);
    public static final Holder<FluidType> LAVA_TYPE = Holder.direct(FluidType.LAVA);

    private NeoForgeMod() {}
}
