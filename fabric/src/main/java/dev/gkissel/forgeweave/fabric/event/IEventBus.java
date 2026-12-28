package dev.gkissel.forgeweave.fabric.event;

import java.io.Serializable;
import java.util.function.Consumer;

/** Where shared code listens for events, and where the Fabric callbacks and mixins post them. */
public interface IEventBus {
    /**
     * A listener. Being serializable is what lets the bus ask a lambda or method reference which event
     * it takes; nothing is ever serialized.
     */
    interface Listener<T extends Event> extends Consumer<T>, Serializable {}

    default <T extends Event> void addListener(Listener<T> listener) {
        addListener(EventPriority.NORMAL, listener);
    }

    <T extends Event> void addListener(EventPriority priority, Listener<T> listener);

    /** The same for a listener that cannot say which event it takes, being held as a plain {@code Consumer}. */
    <T extends Event> void addListener(EventPriority priority, boolean receiveCanceled, Class<T> type, Consumer<T> listener);

    default <T extends Event> void addListener(EventPriority priority, Class<T> type, Consumer<T> listener) {
        addListener(priority, false, type, listener);
    }

    default <T extends Event> void addListener(Class<T> type, Consumer<T> listener) {
        addListener(EventPriority.NORMAL, false, type, listener);
    }

    /** Takes a listener off that was added as a plain {@code Consumer}. */
    void unregister(Consumer<?> listener);

    /** Adds every static method of {@code subscriber} that carries {@code @SubscribeEvent}. */
    void register(Class<?> subscriber);

    /** Whether anyone listens for {@code type}, for a hook that wants to skip building the event. */
    boolean hasListeners(Class<? extends Event> type);

    /** Tells the listeners, highest priority first, and returns {@code event}. */
    <T extends Event> T post(T event);
}
