package dev.gkissel.forgeweave.fabric.transfer;

import net.minecraft.world.item.ItemStack;

/** An {@link IItemHandler} whose slots a menu can set. */
public interface IItemHandlerModifiable extends IItemHandler {
    void setStackInSlot(int slot, ItemStack stack);
}
