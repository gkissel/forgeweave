package dev.gkissel.forgeweave.fabric.transfer;

import java.util.function.Function;

import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.world.item.ItemStack;

import team.reborn.energy.api.EnergyStorage;

import javax.annotation.Nullable;

/**
 * The energy side of the border with other mods. Fabric API has no energy, so mods share Team Reborn's small
 * API, which the jar carries. One unit there is one unit here.
 */
final class EnergyAdapters {
    @Nullable
    static EnergyStorage storage(@Nullable IEnergyStorage handler) {
        return handler == null ? null : handler instanceof Theirs theirs ? theirs.storage : new Ours(handler);
    }

    @Nullable
    static IEnergyStorage handler(@Nullable EnergyStorage storage) {
        return storage == null ? null : storage instanceof Ours ours ? ours.handler : new Theirs(storage);
    }

    /** The buffer of one of our items where another mod has it. Each change puts a changed item back. */
    @Nullable
    static EnergyStorage inItem(ContainerItemContext context, Function<ItemStack, ? extends IEnergyStorage> provider) {
        return provider.apply(context.getItemVariant().toStack()) == null ? null : new OursInItem(context, provider);
    }

    private static int clamp(long amount) {
        return (int) Math.min(Integer.MAX_VALUE, amount);
    }

    /** What an open transaction did to one of our buffers so far, in or, when negative, out. */
    private static final class Moves extends Transactions.Pending<Integer> {
        private final IEnergyStorage store;
        private int moved;

        Moves(IEnergyStorage store) {
            this.store = store;
        }

        long insert(long most, TransactionContext transaction) {
            int before = Math.max(0, moved);
            return add(store.receiveEnergy(clamp(most + before), true) - before, transaction);
        }

        long extract(long most, TransactionContext transaction) {
            int before = Math.max(0, -moved);
            return -add(-(store.extractEnergy(clamp(most + before), true) - before), transaction);
        }

        private int add(int amount, TransactionContext transaction) {
            if (amount != 0) {
                updateSnapshots(transaction);
                moved += amount;
            }
            return amount;
        }

        @Override
        protected Integer createSnapshot() {
            return moved;
        }

        @Override
        protected void readSnapshot(Integer snapshot) {
            moved = snapshot;
        }

        @Override
        protected void onFinalCommit() {
            int amount = moved;
            moved = 0;
            if (amount > 0) {
                store.receiveEnergy(amount, false);
            } else if (amount < 0) {
                store.extractEnergy(-amount, false);
            }
        }
    }

    /** Our buffer, as other mods see it. */
    private record Ours(IEnergyStorage handler) implements EnergyStorage {
        private Moves moves(TransactionContext transaction) {
            return Moves.of(handler, transaction, () -> new Moves(handler));
        }

        @Override
        public boolean supportsInsertion() {
            return handler.canReceive();
        }

        @Override
        public boolean supportsExtraction() {
            return handler.canExtract();
        }

        @Override
        public long insert(long most, TransactionContext transaction) {
            return moves(transaction).insert(most, transaction);
        }

        @Override
        public long extract(long most, TransactionContext transaction) {
            return moves(transaction).extract(most, transaction);
        }

        @Override
        public long getAmount() {
            Moves open = Moves.find(handler);
            return handler.getEnergyStored() + (open == null ? 0 : open.moved);
        }

        @Override
        public long getCapacity() {
            return handler.getMaxEnergyStored();
        }
    }

    private record OursInItem(ContainerItemContext context, Function<ItemStack, ? extends IEnergyStorage> provider)
            implements EnergyStorage {
        private interface Move {
            int run(IEnergyStorage buffer);
        }

        /** Runs {@code move} on a copy of the item and trades the item for the copy. */
        private long exchange(Move move, TransactionContext transaction) {
            ItemStack changed = context.getItemVariant().toStack();
            IEnergyStorage buffer = provider.apply(changed);
            int moved = buffer == null || context.getAmount() < 1 ? 0 : move.run(buffer);
            return moved > 0 && context.exchange(ItemVariant.of(changed), 1, transaction) == 1 ? moved : 0;
        }

        @Override
        public long insert(long most, TransactionContext transaction) {
            return exchange(buffer -> buffer.receiveEnergy(clamp(most), false), transaction);
        }

        @Override
        public long extract(long most, TransactionContext transaction) {
            return exchange(buffer -> buffer.extractEnergy(clamp(most), false), transaction);
        }

        @Override
        public long getAmount() {
            IEnergyStorage buffer = provider.apply(context.getItemVariant().toStack());
            return buffer == null ? 0 : buffer.getEnergyStored();
        }

        @Override
        public long getCapacity() {
            IEnergyStorage buffer = provider.apply(context.getItemVariant().toStack());
            return buffer == null ? 0 : buffer.getMaxEnergyStored();
        }
    }

    /** Another mod's buffer, as we see it. */
    private record Theirs(EnergyStorage storage) implements IEnergyStorage {
        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            return (int) Transactions.run(simulate, open -> storage.insert(toReceive, open));
        }

        @Override
        public int extractEnergy(int toExtract, boolean simulate) {
            return (int) Transactions.run(simulate, open -> storage.extract(toExtract, open));
        }

        @Override
        public int getEnergyStored() {
            return clamp(storage.getAmount());
        }

        @Override
        public int getMaxEnergyStored() {
            return clamp(storage.getCapacity());
        }

        @Override
        public boolean canExtract() {
            return storage.supportsExtraction();
        }

        @Override
        public boolean canReceive() {
            return storage.supportsInsertion();
        }
    }

    private EnergyAdapters() {}
}
