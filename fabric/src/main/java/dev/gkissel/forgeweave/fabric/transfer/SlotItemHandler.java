package dev.gkissel.forgeweave.fabric.transfer;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** A menu slot over one slot of an {@link IItemHandler}. */
public class SlotItemHandler extends Slot {
    private static final SimpleContainer NONE = new SimpleContainer(0);

    private final IItemHandler itemHandler;
    /** The slot of the handler. {@link Slot#index} is the place in the menu. */
    protected final int index;

    public SlotItemHandler(IItemHandler itemHandler, int index, int x, int y) {
        super(NONE, index, x, y);
        this.itemHandler = itemHandler;
        this.index = index;
    }

    public IItemHandler getItemHandler() {
        return itemHandler;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return !stack.isEmpty() && itemHandler.isItemValid(index, stack);
    }

    @Override
    public ItemStack getItem() {
        return itemHandler.getStackInSlot(index);
    }

    @Override
    public void set(ItemStack stack) {
        if (itemHandler instanceof IItemHandlerModifiable modifiable) {
            modifiable.setStackInSlot(index, stack);
        }
        setChanged();
    }

    @Override
    public int getMaxStackSize() {
        return itemHandler.getSlotLimit(index);
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        // What the slot would hold if it were empty.
        int most = stack.getMaxStackSize();
        if (itemHandler instanceof IItemHandlerModifiable modifiable) {
            ItemStack held = itemHandler.getStackInSlot(index);
            modifiable.setStackInSlot(index, ItemStack.EMPTY);
            int rest = itemHandler.insertItem(index, stack.copyWithCount(most), true).getCount();
            modifiable.setStackInSlot(index, held);
            return most - rest;
        }
        ItemStack held = itemHandler.getStackInSlot(index);
        return held.getCount() + most - itemHandler.insertItem(index, stack.copyWithCount(most), true).getCount();
    }

    @Override
    public boolean mayPickup(Player player) {
        return !itemHandler.extractItem(index, 1, true).isEmpty();
    }

    @Override
    public ItemStack remove(int amount) {
        return itemHandler.extractItem(index, amount, false);
    }
}
