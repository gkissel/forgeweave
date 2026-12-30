package dev.gkissel.forgeweave.fabric.handler;

import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import dev.gkissel.forgeweave.fabric.attachment.ValueIOSerializable;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;

/** A plain list of item stacks as a store. It saves in the shape a NeoForge world has it in. */
public class ItemStackHandler implements IItemHandlerModifiable, ValueIOSerializable {
    private static final String ITEMS = "Items";
    private static final String SIZE = "Size";

    protected NonNullList<ItemStack> stacks;

    public ItemStackHandler(int size) {
        stacks = NonNullList.withSize(size, ItemStack.EMPTY);
    }

    protected void onContentsChanged(int slot) {}

    @Override
    public int getSlots() {
        return stacks.size();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return stacks.get(slot);
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        stacks.set(slot, stack);
        onContentsChanged(slot);
    }

    @Override
    public int getSlotLimit(int slot) {
        return 99;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return true;
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        ItemStack held = stacks.get(slot);
        if (stack.isEmpty() || !isItemValid(slot, stack) || !held.isEmpty() && !ItemStack.isSameItemSameComponents(held, stack)) {
            return stack;
        }
        int moved = Math.min(stack.getCount(), Math.min(getSlotLimit(slot), stack.getMaxStackSize()) - held.getCount());
        if (moved <= 0) {
            return stack;
        }
        if (!simulate) {
            setStackInSlot(slot, stack.copyWithCount(held.getCount() + moved));
        }
        return stack.copyWithCount(stack.getCount() - moved);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        ItemStack held = stacks.get(slot);
        int moved = Math.min(amount, Math.min(held.getCount(), held.getMaxStackSize()));
        if (moved <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack taken = held.copyWithCount(moved);
        if (!simulate) {
            setStackInSlot(slot, held.copyWithCount(held.getCount() - moved));
        }
        return taken;
    }

    @Override
    public void serialize(ValueOutput output) {
        ValueOutput.TypedOutputList<ItemStackWithSlot> items = output.list(ITEMS, ItemStackWithSlot.CODEC);
        for (int slot = 0; slot < stacks.size(); slot++) {
            if (!stacks.get(slot).isEmpty()) {
                items.add(new ItemStackWithSlot(slot, stacks.get(slot)));
            }
        }
        output.putInt(SIZE, stacks.size());
    }

    @Override
    public void deserialize(ValueInput input) {
        stacks = NonNullList.withSize(input.getIntOr(SIZE, stacks.size()), ItemStack.EMPTY);
        for (ItemStackWithSlot item : input.listOrEmpty(ITEMS, ItemStackWithSlot.CODEC)) {
            if (item.isValidInContainer(stacks.size())) {
                stacks.set(item.slot(), item.stack());
            }
        }
        onLoad();
    }

    protected void onLoad() {}
}
