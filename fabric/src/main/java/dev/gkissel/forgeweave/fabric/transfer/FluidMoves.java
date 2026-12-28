package dev.gkissel.forgeweave.fabric.transfer;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import dev.gkissel.forgeweave.fabric.transfer.IFluidHandler.FluidAction;

/** The moves of a transaction that is still open in one of our fluid stores. */
final class FluidMoves extends Transactions.Pending<List<FluidMoves.Move>> {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** {@code amount} millibuckets went in, or came out when it is negative. */
    record Move(FluidVariant variant, int amount) {}

    private final IFluidHandler store;
    private List<Move> moves = List.of();

    private FluidMoves(IFluidHandler store) {
        this.store = store;
    }

    static FluidMoves of(IFluidHandler store, TransactionContext transaction) {
        return of(store, transaction, () -> new FluidMoves(store));
    }

    private int moved(FluidVariant variant, int sign) {
        int sum = 0;
        for (Move move : moves) {
            if (move.amount * sign > 0 && move.variant.equals(variant)) {
                sum += move.amount * sign;
            }
        }
        return sum;
    }

    /** What the tank holds as far as the transaction knows. */
    static FluidStack held(IFluidHandler store, int tank) {
        FluidStack held = store.getFluidInTank(tank);
        FluidMoves pending = find(store);
        if (pending == null || pending.moves.isEmpty()) {
            return held;
        }
        for (Move move : pending.moves) {
            if (tank == pending.tankOf(move.variant)) {
                FluidStack moved = held.isEmpty() ? StorageAdapters.stack(move.variant, 1) : held;
                held = moved.copyWithAmount(held.getAmount() + move.amount);
            }
        }
        return held;
    }

    /** The tank that has the fluid, or else the first empty one. */
    private int tankOf(FluidVariant variant) {
        int empty = -1;
        for (int tank = 0; tank < store.getTanks(); tank++) {
            FluidStack held = store.getFluidInTank(tank);
            if (held.isEmpty()) {
                empty = empty < 0 ? tank : empty;
            } else if (StorageAdapters.variant(held).equals(variant)) {
                return tank;
            }
        }
        return empty;
    }

    long fill(FluidVariant variant, long droplets, TransactionContext transaction) {
        for (Move move : moves) {
            if (!move.variant.equals(variant)) {
                return 0; // the store cannot say what it would take after a move it has not seen
            }
        }
        int before = moved(variant, 1);
        return move(variant, droplets, before, 1, transaction,
                most -> store.fill(StorageAdapters.stack(variant, most), FluidAction.SIMULATE));
    }

    long drain(FluidVariant variant, long droplets, TransactionContext transaction) {
        int before = moved(variant, -1);
        return move(variant, droplets, before, -1, transaction,
                most -> store.drain(StorageAdapters.stack(variant, most), FluidAction.SIMULATE).getAmount());
    }

    private interface Simulated {
        int move(int most);
    }

    /** Moves up to {@code droplets}, in an amount that is whole on both sides. */
    private long move(FluidVariant variant, long droplets, int before, int sign, TransactionContext transaction, Simulated store) {
        int step = StorageAdapters.step(variant);
        int most = (int) Math.min((Integer.MAX_VALUE - before) / step * step, StorageAdapters.toMillibuckets(variant, droplets));
        while (most > 0) {
            int moved = store.move(most + before) - before;
            if (moved > 0 && moved % step == 0) {
                updateSnapshots(transaction);
                moves = new ArrayList<>(moves);
                moves.add(new Move(variant, moved * sign));
                return StorageAdapters.toDroplets(variant, moved);
            }
            most = moved - moved % step;
        }
        return 0;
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
            int left = move.amount > 0
                    ? move.amount - store.fill(StorageAdapters.stack(move.variant, move.amount), FluidAction.EXECUTE)
                    : -move.amount - store.drain(StorageAdapters.stack(move.variant, -move.amount), FluidAction.EXECUTE).getAmount();
            if (left != 0) {
                LOGGER.error("{} said it would move {} and left {} mB of it", store, move, left);
            }
        }
    }
}
