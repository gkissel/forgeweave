package dev.gkissel.forgeweave.fabric.transfer;

/** Storage in numbered slots. Fluids are counted in millibuckets. */
public interface ResourceHandler<T extends Resource> {
    int size();

    T getResource(int index);

    long getAmountAsLong(int index);

    /** The most of {@code resource} the slot can hold, or of anything at all when it is empty. */
    long getCapacityAsLong(int index, T resource);

    boolean isValid(int index, T resource);

    /** Puts up to {@code amount} in one slot, and says how much went in. */
    int insert(int index, T resource, int amount, TransactionContext transaction);

    /** Takes up to {@code amount} from one slot, and says how much came out. */
    int extract(int index, T resource, int amount, TransactionContext transaction);

    default int getAmountAsInt(int index) {
        return (int) Math.min(Integer.MAX_VALUE, getAmountAsLong(index));
    }

    default int getCapacityAsInt(int index, T resource) {
        return (int) Math.min(Integer.MAX_VALUE, getCapacityAsLong(index, resource));
    }

    default int insert(T resource, int amount, TransactionContext transaction) {
        int moved = 0;
        for (int index = 0; index < size() && moved < amount; index++) {
            moved += insert(index, resource, amount - moved, transaction);
        }
        return moved;
    }

    default int extract(T resource, int amount, TransactionContext transaction) {
        int moved = 0;
        for (int index = 0; index < size() && moved < amount; index++) {
            moved += extract(index, resource, amount - moved, transaction);
        }
        return moved;
    }
}
