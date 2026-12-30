package dev.gkissel.forgeweave.fabric.transfer;

import javax.annotation.Nullable;

/** A transaction this side opened. Closing it without {@link #commit()} undoes what happened in it. */
public final class Transaction implements TransactionContext, AutoCloseable {
    private final net.fabricmc.fabric.api.transfer.v1.transaction.Transaction transaction;

    private Transaction(net.fabricmc.fabric.api.transfer.v1.transaction.Transaction transaction) {
        this.transaction = transaction;
    }

    public static Transaction openRoot() {
        return new Transaction(net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.openOuter());
    }

    /** Opens one inside {@code parent}, or a root one when there is none. */
    public static Transaction open(@Nullable TransactionContext parent) {
        return parent == null ? openRoot() : new Transaction(parent.fabric().openNested());
    }

    /** The innermost transaction open on this thread, whoever opened it. */
    @Nullable
    public static TransactionContext getCurrentOpenedTransaction() {
        var current = net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.getCurrentUnsafe();
        return current == null ? null : TransactionContext.of(current);
    }

    @Override
    public net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext fabric() {
        return transaction;
    }

    public void commit() {
        transaction.commit();
    }

    @Override
    public void close() {
        transaction.close();
    }
}
