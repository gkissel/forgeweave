package dev.gkissel.forgeweave.fabric.transfer;

/** Overwrites a slot. */
@FunctionalInterface
public interface IndexModifier<T extends Resource> {
    void set(int index, T resource, int amount);
}
