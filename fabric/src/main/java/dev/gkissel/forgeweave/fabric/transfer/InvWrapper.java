package dev.gkissel.forgeweave.fabric.transfer;

import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/** A game container as an {@link IItemHandler}. */
public class InvWrapper implements IItemHandlerModifiable {
    private final Container inv;

    public InvWrapper(Container inv) {
        this.inv = inv;
    }

    public Container getInv() {
        return inv;
    }

    @Override
    public int getSlots() {
        return inv.getContainerSize();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return inv.getItem(slot);
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        inv.setItem(slot, stack);
    }

    @Override
    public int getSlotLimit(int slot) {
        return inv.getMaxStackSize();
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return inv.canPlaceItem(slot, stack);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        ItemStack held = inv.getItem(slot);
        if (stack.isEmpty() || !inv.canPlaceItem(slot, stack) || !held.isEmpty() && !ItemStack.isSameItemSameComponents(held, stack)) {
            return stack;
        }
        int moved = Math.min(stack.getCount(), Math.min(getSlotLimit(slot), stack.getMaxStackSize()) - held.getCount());
        if (moved <= 0) {
            return stack;
        }
        if (!simulate) {
            inv.setItem(slot, stack.copyWithCount(held.getCount() + moved));
            inv.setChanged();
        }
        return stack.copyWithCount(stack.getCount() - moved);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        ItemStack held = inv.getItem(slot);
        int moved = Math.min(amount, Math.min(held.getCount(), held.getMaxStackSize()));
        if (moved <= 0) {
            return ItemStack.EMPTY;
        }
        if (simulate) {
            return held.copyWithCount(moved);
        }
        ItemStack taken = inv.removeItem(slot, moved);
        inv.setChanged();
        return taken;
    }
}
