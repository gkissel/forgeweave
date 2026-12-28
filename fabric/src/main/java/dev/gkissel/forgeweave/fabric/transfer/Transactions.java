package dev.gkissel.forgeweave.fabric.transfer;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;

import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;

/**
 * Brings the two ways of moving things together. Our stores simulate a move or do it. Fabric's move inside a
 * transaction that may still be called off.
 */
final class Transactions {
    /** A move in another mod's store. When it is only simulated, the transaction is called off again. */
    static long run(boolean simulate, ToLongFunction<Transaction> move) {
        if (Transaction.getLifecycle() != Transaction.Lifecycle.OPEN && Transaction.getLifecycle() != Transaction.Lifecycle.NONE) {
            return 0; // one is just closing, and nothing may move until it has
        }
        try (Transaction transaction = Transaction.openNested(Transaction.getCurrentUnsafe())) {
            long moved = move.applyAsLong(transaction);
            if (!simulate) {
                transaction.commit();
            }
            return moved;
        }
    }

    /**
     * What the open transaction did to one of our stores so far. Nothing has happened to the store itself: each
     * move was simulated there, and happens for real once the outermost transaction is done.
     */
    abstract static class Pending<L> extends SnapshotParticipant<L> {
        private static final ThreadLocal<Map<Object, Pending<?>>> OPEN = ThreadLocal.withInitial(IdentityHashMap::new);

        /** The pending moves of {@code store}, or null outside of a transaction that has any. */
        @SuppressWarnings("unchecked")
        static <P extends Pending<?>> P find(Object store) {
            return (P) OPEN.get().get(store);
        }

        @SuppressWarnings("unchecked")
        static <P extends Pending<?>> P of(Object store, TransactionContext transaction, Supplier<P> create) {
            Map<Object, Pending<?>> open = OPEN.get();
            Pending<?> found = open.get(store);
            if (found == null) {
                found = create.get();
                open.put(store, found);
                // Added before the participant's own, so it runs after it.
                transaction.addOuterCloseCallback(result -> open.remove(store));
            }
            return (P) found;
        }
    }

    private Transactions() {}
}
