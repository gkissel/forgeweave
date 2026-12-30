package dev.gkissel.forgeweave.fabric.transfer;

/** An energy buffer. */
public interface EnergyHandler {
    long getAmountAsLong();

    long getCapacityAsLong();

    int insert(int amount, TransactionContext transaction);

    int extract(int amount, TransactionContext transaction);

    default int getAmountAsInt() {
        return (int) Math.min(Integer.MAX_VALUE, getAmountAsLong());
    }

    default int getCapacityAsInt() {
        return (int) Math.min(Integer.MAX_VALUE, getCapacityAsLong());
    }
}
