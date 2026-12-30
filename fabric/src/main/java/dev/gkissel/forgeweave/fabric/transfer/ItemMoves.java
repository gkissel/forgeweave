package dev.gkissel.forgeweave.fabric.transfer;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.world.item.ItemStack;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

/** The moves of a transaction that is still open in one of our item stores. */
final class ItemMoves extends Transactions.Pending<List<ItemMoves.Move>> {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** {@code amount} went into the slot, or came out when it is negative. */
    record Move(int slot, ItemVariant variant, int amount) {}

    private final IItemHandler store;
    private List<Move> moves = List.of();

    private ItemMoves(IItemHandler store) {
        this.store = store;
    }

    static ItemMoves of(IItemHandler store, TransactionContext transaction) {
        return of(store, transaction, () -> new ItemMoves(store));
    }

    /** How much of {@code variant} went into ({@code sign} 1) or out of (-1) the slot already. */
    private int moved(int slot, ItemVariant variant, int sign) {
        int sum = 0;
        for (Move move : moves) {
            if (move.slot == slot && move.amount * sign > 0 && move.variant.equals(variant)) {
                sum += move.amount * sign;
            }
        }
        return sum;
    }

    /** What the slot holds as far as the transaction knows. */
    static ItemStack held(IItemHandler store, int slot) {
        ItemStack held = store.getStackInSlot(slot);
        ItemMoves pending = find(store);
        if (pending == null) {
            return held;
        }
        for (Move move : pending.moves) {
            if (move.slot == slot) {
                ItemStack moved = held.isEmpty() ? move.variant.toStack() : held;
                held = moved.copyWithCount(held.getCount() + move.amount);
            }
        }
        return held;
    }

    long insert(int slot, ItemVariant variant, long most, TransactionContext transaction) {
        for (Move move : moves) {
            if (move.slot == slot && !move.variant.equals(variant)) {
                return 0; // the store cannot say what it would take after a move it has not seen
            }
        }
        int before = moved(slot, variant, 1);
        int asked = (int) Math.min(variant.getItem().getDefaultMaxStackSize() * 64L, most) + before;
        ItemStack stack = variant.toStack(asked);
        return add(slot, variant, asked - store.insertItem(slot, stack, true).getCount() - before, transaction);
    }

    long extract(int slot, ItemVariant variant, long most, TransactionContext transaction) {
        if (!variant.matches(store.getStackInSlot(slot))) {
            return 0;
        }
        int before = moved(slot, variant, -1);
        ItemStack taken = store.extractItem(slot, (int) Math.min(Integer.MAX_VALUE - before, most) + before, true);
        return variant.matches(taken) ? -add(slot, variant, -(taken.getCount() - before), transaction) : 0;
    }

    private int add(int slot, ItemVariant variant, int amount, TransactionContext transaction) {
        if (amount == 0) {
            return 0;
        }
        updateSnapshots(transaction);
        moves = new ArrayList<>(moves);
        moves.add(new Move(slot, variant, amount));
        return amount;
    }

    @Override
    protected List<Move> createSnapshot() {
        return moves; // a new list for each move, so this one stays as it is
    }

    @Override
    protected void readSnapshot(List<Move> snapshot) {
        moves = snapshot;
    }

    @Override
    protected void onFinalCommit() {
        List<Move> done = moves;
        moves = List.of();
        for (Move move : done) {
            int left = move.amount > 0 ? store.insertItem(move.slot, move.variant.toStack(move.amount), false).getCount()
                    : -move.amount - store.extractItem(move.slot, -move.amount, false).getCount();
            if (left != 0) {
                LOGGER.error("{} said it would move {} and left {} of it", store, move, left);
            }
        }
    }
}
