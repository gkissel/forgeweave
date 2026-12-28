package dev.gkissel.forgeweave.fabric.event;

/** An {@link Event} a listener can stop. The rest of the listeners then no longer hear it. */
public interface ICancellableEvent {
    boolean isCanceled();

    void setCanceled(boolean canceled);
}
