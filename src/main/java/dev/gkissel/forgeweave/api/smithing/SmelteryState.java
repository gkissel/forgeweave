package dev.gkissel.forgeweave.api.smithing;

import java.util.List;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.fluids.FluidStack;

/**
 * A smeltery at one moment. The stacks are copies.
 *
 * @param formed      whether the structure is complete. While it isn't, nothing melts and there are no slots
 * @param status      why it is formed or not, in the words the core tells a player
 * @param temperature how hot it is, or how hot the fuel it has would make it. 0 without usable fuel
 * @param fuel        what is in the tank that feeds it, or the fuel sample of an energized tank
 * @param energy      what that energized tank holds, 0 without one
 * @param burnTicks   how many game ticks the fuel already burning still lasts, 0 when none burns. They only
 *                    count down while something melts
 * @param fluids      the molten contents, the one a drain gives first in front
 * @param capacity    how much fits in all, in mB
 * @param alloying    whether it combines metals into alloys, see {@link Stations#setAlloying}
 * @param slots       one per block of space inside, empty ones included
 */
public record SmelteryState(boolean formed, Component status, int temperature, FluidStack fuel, int energy,
        int burnTicks, List<FluidStack> fluids, int capacity, boolean alloying,
        List<Slot> slots) {

    /**
     * Room for one item.
     *
     * @param item     what is melting, or empty
     * @param progress how far it is, from 0 to 1
     * @param blocked  whether it is done but the smeltery is too full to take the metal
     */
    public record Slot(ItemStack item, float progress, boolean blocked) {}

    public SmelteryState {
        fluids = List.copyOf(fluids);
        slots = List.copyOf(slots);
    }
}
