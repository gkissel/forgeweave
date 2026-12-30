package dev.gkissel.forgeweave.fabric.transfer;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** A plain list of item stacks as a store. It saves in the shape a NeoForge world has it in. */
public class ItemStackHandler implements IItemHandlerModifiable {
    private static final String ITEMS = "Items";
    private static final String SLOT = "Slot";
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

    public CompoundTag serializeNBT(HolderLookup.Provider registries) {
        ListTag items = new ListTag();
        for (int slot = 0; slot < stacks.size(); slot++) {
            if (!stacks.get(slot).isEmpty()) {
                CompoundTag item = new CompoundTag();
                item.putInt(SLOT, slot);
                items.add(stacks.get(slot).save(registries, item));
            }
        }
        CompoundTag tag = new CompoundTag();
        tag.put(ITEMS, items);
        tag.putInt(SIZE, stacks.size());
        return tag;
    }

    public void deserializeNBT(HolderLookup.Provider registries, CompoundTag tag) {
        stacks = NonNullList.withSize(tag.contains(SIZE, Tag.TAG_INT) ? tag.getInt(SIZE) : stacks.size(), ItemStack.EMPTY);
        for (Tag entry : tag.getList(ITEMS, Tag.TAG_COMPOUND)) {
            CompoundTag item = (CompoundTag) entry;
            int slot = item.getInt(SLOT);
            if (slot >= 0 && slot < stacks.size()) {
                ItemStack.parse(registries, item).ifPresent(stack -> stacks.set(slot, stack));
            }
        }
        onLoad();
    }

    protected void onLoad() {}
}
