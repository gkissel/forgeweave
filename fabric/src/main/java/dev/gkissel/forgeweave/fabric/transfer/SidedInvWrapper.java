package dev.gkissel.forgeweave.fabric.transfer;

import net.minecraft.core.Direction;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;

/** One side of a game container that has rules about its sides, such as a furnace. */
public class SidedInvWrapper implements IItemHandlerModifiable {
    private final WorldlyContainer inv;
    private final InvWrapper all;
    private final Direction side;

    public SidedInvWrapper(WorldlyContainer inv, Direction side) {
        this.inv = inv;
        this.all = new InvWrapper(inv);
        this.side = side;
    }

    private int slot(int slot) {
        return inv.getSlotsForFace(side)[slot];
    }

    @Override
    public int getSlots() {
        return inv.getSlotsForFace(side).length;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return all.getStackInSlot(slot(slot));
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        all.setStackInSlot(slot(slot), stack);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        return inv.canPlaceItemThroughFace(slot(slot), stack, side) ? all.insertItem(slot(slot), stack, simulate) : stack;
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return inv.canTakeItemThroughFace(slot(slot), getStackInSlot(slot), side) ? all.extractItem(slot(slot), amount, simulate) : ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        return all.getSlotLimit(slot(slot));
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return inv.canPlaceItemThroughFace(slot(slot), stack, side) && all.isItemValid(slot(slot), stack);
    }
}
