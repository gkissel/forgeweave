package dev.gkissel.forgeweave.block;

import javax.annotation.Nullable;

import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * A multiblock a {@link CasterPartBlock} can sit in: the smeltery cores, the seared furnace and the
 * seared reservoir. It lends the Caster its size, its heat and its tank, and wakes it when fuel or
 * fluid it was waiting for turns up.
 */
public interface CasterHost extends TankOwner {
    /** Where it stands, or {@code null} while it isn't finished. */
    @Nullable
    SmelteryStructure structure();

    /** The name shown beside the Caster's own, such as "Nether Core". */
    Component casterHostName();

    /** How many items one cycle may cast: one per slot of the multiblock. */
    int casterSlots();

    /** What the multiblock multiplies an ore's metal by. */
    float casterYield();

    /** The heat a Caster melts on, or {@code null} where there is none and it can only cast from the tank. */
    @Nullable
    MeltHeat casterHeat();

    /** The tank a Caster may cast from, or {@code null} where there is none. */
    @Nullable
    SmelteryTank casterTank();

    /** What the fuel gauge shows. */
    CasterFuel casterFuel();

    /** The Casters asleep until this multiblock's fuel, energy or tank changes. */
    CasterWaiters casterWaiters();

    /** The Casters and Hubs in its walls. */
    CasterCrew casterCrew();

    /**
     * The heat source feeding a multiblock.
     *
     * @param fluid          the fuel in the wall tank, or an energized tank's fuel sample
     * @param energy         the energized tank's buffer, 0 while a wall tank is the source
     * @param energyCapacity 0 while a wall tank is the source
     * @param temperature    the heat it gives, 0 when it can't give any
     * @param electric       whether the walls hold an energized tank at all
     */
    record CasterFuel(FluidStack fluid, int energy, int energyCapacity, int temperature, boolean electric) {
        static final CasterFuel NONE = new CasterFuel(FluidStack.EMPTY, 0, 0, 0, false);
    }
}
