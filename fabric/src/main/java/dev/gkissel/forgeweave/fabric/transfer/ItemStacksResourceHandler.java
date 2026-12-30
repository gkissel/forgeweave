package dev.gkissel.forgeweave.fabric.transfer;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;

/** A plain list of item stacks as a store. */
public class ItemStacksResourceHandler implements ResourceHandler<ItemResource> {
    protected NonNullList<ItemStack> stacks;
    private final SnapshotJournal<List<ItemStack>> journal = new SnapshotJournal<>() {
        @Override
        protected List<ItemStack> createSnapshot() {
            return new ArrayList<>(stacks); // stacks are replaced here, never changed
        }

        @Override
        protected void revertToSnapshot(List<ItemStack> snapshot) {
            for (int i = 0; i < snapshot.size(); i++) {
                stacks.set(i, snapshot.get(i));
            }
        }
    };

    public ItemStacksResourceHandler(int size) {
        this(NonNullList.withSize(size, ItemStack.EMPTY));
    }

    public ItemStacksResourceHandler(NonNullList<ItemStack> stacks) {
        this.stacks = stacks;
    }

    public void set(int index, ItemResource resource, int amount) {
        stacks.set(index, resource.toStack(amount));
        onContentsChanged(index);
    }

    protected void onContentsChanged(int index) {}

    protected int getCapacity(int index, ItemResource resource) {
        return resource.isEmpty() ? 99 : Math.min(99, resource.getMaxStackSize());
    }

    @Override
    public int size() {
        return stacks.size();
    }

    @Override
    public ItemResource getResource(int index) {
        return ItemResource.of(stacks.get(index));
    }

    @Override
    public long getAmountAsLong(int index) {
        return stacks.get(index).getCount();
    }

    @Override
    public long getCapacityAsLong(int index, ItemResource resource) {
        return getCapacity(index, resource);
    }

    @Override
    public boolean isValid(int index, ItemResource resource) {
        return true;
    }

    @Override
    public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        ItemStack held = stacks.get(index);
        if (!held.isEmpty() && !resource.matches(held) || !isValid(index, resource)) {
            return 0;
        }
        int moved = Math.min(amount, getCapacity(index, resource) - held.getCount());
        if (moved <= 0) {
            return 0;
        }
        journal.updateSnapshots(transaction);
        set(index, resource, held.getCount() + moved);
        return moved;
    }

    @Override
    public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        ItemStack held = stacks.get(index);
        int moved = Math.min(amount, held.getCount());
        if (moved <= 0 || !resource.matches(held)) {
            return 0;
        }
        journal.updateSnapshots(transaction);
        set(index, resource, held.getCount() - moved);
        return moved;
    }
}
