package dev.gkissel.forgeweave.fabric.event;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.SerializedLambda;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import dev.gkissel.forgeweave.fabric.loader.SubscribeEvent;

/** The one {@link IEventBus}. Mod loading events and game events share it, since no event is both. */
public final class EventBus implements IEventBus {
    public static final EventBus INSTANCE = new EventBus();

    private record Entry(Class<?> type, EventPriority priority, boolean receiveCanceled, Consumer<Event> listener) {}

    private final List<Entry> entries = new CopyOnWriteArrayList<>();
    /** The listeners for each event class posted so far, sorted. Adding a listener empties it. */
    private final ConcurrentHashMap<Class<?>, Entry[]> sorted = new ConcurrentHashMap<>();

    @Override
    public <T extends Event> void addListener(EventPriority priority, Listener<T> listener) {
        add(eventTypeOf(listener), priority, false, listener);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, boolean receiveCanceled, Class<T> type,
            Consumer<T> listener) {
        add(type, priority, receiveCanceled, listener);
    }

    @Override
    public void unregister(Consumer<?> listener) {
        entries.removeIf(entry -> entry.listener == listener);
        sorted.clear();
    }

    @Override
    public void register(Class<?> subscriber) {
        for (Method method : subscriber.getDeclaredMethods()) {
            SubscribeEvent annotation = method.getAnnotation(SubscribeEvent.class);
            if (annotation == null) {
                continue;
            }
            if (!Modifier.isStatic(method.getModifiers()) || method.getParameterCount() != 1) {
                throw new IllegalArgumentException("Not a static method with one event parameter: " + method);
            }
            Class<?> type = method.getParameterTypes()[0];
            try {
                MethodHandle handle = MethodHandles.privateLookupIn(subscriber, MethodHandles.lookup()).unreflect(method)
                        .asType(MethodType.methodType(void.class, Event.class));
                add(type, annotation.priority(), false, event -> {
                    try {
                        handle.invokeExact(event);
                    } catch (Throwable failure) {
                        throw sneaky(failure);
                    }
                });
            } catch (IllegalAccessException impossible) {
                throw new IllegalStateException(impossible);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable> RuntimeException sneaky(Throwable failure) throws E {
        throw (E) failure;
    }

    @SuppressWarnings("unchecked")
    private void add(Class<?> type, EventPriority priority, boolean receiveCanceled, Consumer<? extends Event> listener) {
        entries.add(new Entry(type, priority, receiveCanceled, (Consumer<Event>) listener));
        sorted.clear();
    }

    private Entry[] listeners(Class<?> type) {
        return sorted.computeIfAbsent(type, posted -> entries.stream()
                .filter(entry -> entry.type.isAssignableFrom(posted))
                // Within a priority, NeoForge tells the listeners of the event's own class before those of its
                // parents. The sort is stable, so the rest stay in the order they were added.
                .sorted(Comparator.comparing(Entry::priority).thenComparing(entry -> -depth(entry.type)))
                .toArray(Entry[]::new));
    }

    /** How many classes are above {@code type}. */
    private static int depth(Class<?> type) {
        int depth = 0;
        for (Class<?> parent = type.getSuperclass(); parent != null; parent = parent.getSuperclass()) {
            depth++;
        }
        return depth;
    }

    @Override
    public boolean hasListeners(Class<? extends Event> type) {
        return listeners(type).length > 0;
    }

    @Override
    public <T extends Event> T post(T event) {
        ICancellableEvent cancellable = event instanceof ICancellableEvent can ? can : null;
        for (Entry entry : listeners(event.getClass())) {
            if (cancellable == null || entry.receiveCanceled || !cancellable.isCanceled()) {
                entry.listener.accept(event);
            }
        }
        return event;
    }

    private static Class<?> eventTypeOf(Listener<?> listener) {
        try {
            Method writeReplace = listener.getClass().getDeclaredMethod("writeReplace");
            writeReplace.setAccessible(true);
            SerializedLambda lambda = (SerializedLambda) writeReplace.invoke(listener);
            return MethodType.fromMethodDescriptorString(lambda.getInstantiatedMethodType(),
                    listener.getClass().getClassLoader()).parameterType(0);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalArgumentException("Pass a lambda or a method reference: " + listener, failure);
        }
    }

    private EventBus() {}
}
