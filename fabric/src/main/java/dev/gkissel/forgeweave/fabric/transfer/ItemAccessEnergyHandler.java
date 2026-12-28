package dev.gkissel.forgeweave.fabric.transfer;

import net.minecraft.core.component.DataComponentType;

/** An energy buffer kept in a number on an item, written back through an {@link ItemAccess}. */
public class ItemAccessEnergyHandler implements EnergyHandler {
    protected final ItemAccess itemAccess;
    protected final DataComponentType<Integer> energyComponent;
    protected final int capacity;

    public ItemAccessEnergyHandler(ItemAccess access, DataComponentType<Integer> component, int capacity) {
        this.itemAccess = access;
        this.energyComponent = component;
        this.capacity = capacity;
    }

    /** {@code accessResource} holding {@code newAmount}. */
    protected ItemResource update(ItemResource accessResource, int newAmount) {
        return accessResource.with(energyComponent, newAmount);
    }

    @Override
    public long getAmountAsLong() {
        return itemAccess.getResource().getOrDefault(energyComponent, 0);
    }

    @Override
    public long getCapacityAsLong() {
        return capacity;
    }

    @Override
    public int insert(int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonNegative(amount);
        return change(Math.min(amount, capacity - getAmountAsInt()), transaction);
    }

    @Override
    public int extract(int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonNegative(amount);
        return -change(-Math.min(amount, getAmountAsInt()), transaction);
    }

    private int change(int by, TransactionContext transaction) {
        if (by == 0 || itemAccess.getAmount() != 1) {
            return 0;
        }
        ItemResource changed = update(itemAccess.getResource(), getAmountAsInt() + by);
        return itemAccess.exchange(changed, 1, transaction) == 1 ? by : 0;
    }
}
