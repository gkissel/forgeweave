package dev.gkissel.forgeweave.fabric.transfer;

import javax.annotation.Nullable;

import team.reborn.energy.api.EnergyStorage;

/**
 * The energy side of the border with other mods. Fabric API has no energy, so mods share Team Reborn's small
 * API, which the jar carries. One unit there is one unit here.
 */
final class EnergyAdapters {
    @Nullable
    static EnergyStorage storage(@Nullable EnergyHandler handler) {
        return handler == null ? null : handler instanceof Theirs theirs ? theirs.storage : new Ours(handler);
    }

    @Nullable
    static EnergyHandler handler(@Nullable EnergyStorage storage) {
        return storage == null ? null : storage instanceof Ours ours ? ours.handler : new Theirs(storage);
    }

    /** Our buffer, as other mods see it. */
    private record Ours(EnergyHandler handler) implements EnergyStorage {
        @Override
        public long insert(long most, net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext transaction) {
            return handler.insert((int) Math.min(Integer.MAX_VALUE, most), TransactionContext.of(transaction));
        }

        @Override
        public long extract(long most, net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext transaction) {
            return handler.extract((int) Math.min(Integer.MAX_VALUE, most), TransactionContext.of(transaction));
        }

        @Override
        public long getAmount() {
            return handler.getAmountAsLong();
        }

        @Override
        public long getCapacity() {
            return handler.getCapacityAsLong();
        }
    }

    /** Another mod's buffer, as we see it. */
    private record Theirs(EnergyStorage storage) implements EnergyHandler {
        @Override
        public long getAmountAsLong() {
            return storage.getAmount();
        }

        @Override
        public long getCapacityAsLong() {
            return storage.getCapacity();
        }

        @Override
        public int insert(int amount, TransactionContext transaction) {
            return (int) storage.insert(amount, transaction.fabric());
        }

        @Override
        public int extract(int amount, TransactionContext transaction) {
            return (int) storage.extract(amount, transaction.fabric());
        }
    }

    private EnergyAdapters() {}
}
