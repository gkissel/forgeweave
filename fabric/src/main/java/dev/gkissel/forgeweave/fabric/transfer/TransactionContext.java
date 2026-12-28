package dev.gkissel.forgeweave.fabric.transfer;

/** An open transaction, as a store sees it. Wraps Fabric's own, so both kinds of store share one. */
public interface TransactionContext {
    net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext fabric();

    static TransactionContext of(net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext context) {
        return () -> context;
    }
}
