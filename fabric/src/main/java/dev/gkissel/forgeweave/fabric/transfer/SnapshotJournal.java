package dev.gkissel.forgeweave.fabric.transfer;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext.CloseCallback;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext.Result;

/**
 * Undoes changes to one piece of storage. {@link #updateSnapshots} goes before each change: it keeps one
 * copy of the storage per open transaction, taken before that transaction's first change.
 */
public abstract class SnapshotJournal<S> implements CloseCallback {
    /** By nesting depth, {@code null} where that transaction has changed nothing. */
    private final List<S> snapshots = new ArrayList<>();

    protected abstract S createSnapshot();

    protected abstract void revertToSnapshot(S snapshot);

    /** Every change since {@code originalState} is final. */
    protected void onRootCommit(S originalState) {}

    /** Whether a change is waiting for its transaction to end, so that it may still be taken back. */
    public boolean isInTransaction() {
        return snapshots.stream().anyMatch(Objects::nonNull);
    }

    public void updateSnapshots(TransactionContext transaction) {
        int depth = transaction.fabric().nestingDepth();
        while (snapshots.size() <= depth) {
            snapshots.add(null);
        }
        if (snapshots.get(depth) == null) {
            snapshots.set(depth, createSnapshot());
            transaction.fabric().addCloseCallback(this);
        }
    }

    @Override
    public void onClose(net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext transaction, Result result) {
        int depth = transaction.nestingDepth();
        S snapshot = snapshots.set(depth, null);
        if (result.wasAborted()) {
            revertToSnapshot(snapshot);
        } else if (depth == 0) {
            transaction.addOuterCloseCallback(ignored -> onRootCommit(snapshot));
        } else if (snapshots.get(depth - 1) == null) {
            // The parent changed nothing itself before this, so its undo starts here too.
            snapshots.set(depth - 1, snapshot);
            transaction.getOpenTransaction(depth - 1).addCloseCallback(this);
        }
    }
}
