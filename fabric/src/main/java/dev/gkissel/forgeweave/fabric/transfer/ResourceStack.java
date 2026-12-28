package dev.gkissel.forgeweave.fabric.transfer;

/** Some amount of a resource. */
public record ResourceStack<T extends Resource>(T resource, int amount) {
    public boolean isEmpty() {
        return amount <= 0 || resource.isEmpty();
    }
}
