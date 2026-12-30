package dev.gkissel.forgeweave.fabric.event;

/** An {@link Event} a listener can stop. The rest of the listeners then no longer hear it. */
public interface ICancellableEvent {
    default boolean isCanceled() {
        return ((Event) this).canceled;
    }

    default void setCanceled(boolean canceled) {
        ((Event) this).canceled = canceled;
    }
}
