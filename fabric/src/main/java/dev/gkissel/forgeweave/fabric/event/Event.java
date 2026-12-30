package dev.gkissel.forgeweave.fabric.event;

/** Something that happened, which listeners on an {@link IEventBus} hear about and may change. */
public abstract class Event {
    /** Kept here so that {@link ICancellableEvent} needs nothing from the events that carry it. */
    boolean canceled;
}
