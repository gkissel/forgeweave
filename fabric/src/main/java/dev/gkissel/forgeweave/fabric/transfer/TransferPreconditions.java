package dev.gkissel.forgeweave.fabric.transfer;

/** Argument checks for a store. */
public final class TransferPreconditions {
    public static void checkNonNegative(int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("A negative amount: " + amount);
        }
    }

    public static void checkNonEmpty(Resource resource) {
        if (resource.isEmpty()) {
            throw new IllegalArgumentException("An empty resource");
        }
    }

    public static void checkNonEmptyNonNegative(Resource resource, int amount) {
        checkNonEmpty(resource);
        checkNonNegative(amount);
    }

    private TransferPreconditions() {}
}
