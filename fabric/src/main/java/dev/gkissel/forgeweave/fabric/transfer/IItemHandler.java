package dev.gkissel.forgeweave.fabric.transfer;

import net.minecraft.world.item.ItemStack;

/** Items in numbered slots. A simulated move answers what a real one would do and changes nothing. */
public interface IItemHandler {
    int getSlots();

    /** What the slot holds. The caller must not change it. */
    ItemStack getStackInSlot(int slot);

    /** Puts {@code stack} in a slot and returns what did not fit. {@code stack} itself stays as it was. */
    ItemStack insertItem(int slot, ItemStack stack, boolean simulate);

    /** Takes up to {@code amount} out of a slot. */
    ItemStack extractItem(int slot, int amount, boolean simulate);

    int getSlotLimit(int slot);

    boolean isItemValid(int slot, ItemStack stack);
}
