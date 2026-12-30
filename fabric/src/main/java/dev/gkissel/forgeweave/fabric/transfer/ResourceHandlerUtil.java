package dev.gkissel.forgeweave.fabric.transfer;

import java.util.function.Predicate;

import javax.annotation.Nullable;

/** Moves things between stores. */
public final class ResourceHandlerUtil {
    /** Fills slots that already hold {@code resource} before empty ones. */
    public static <T extends Resource> int insertStacking(ResourceHandler<T> handler, T resource, int amount,
            TransactionContext transaction) {
        int moved = 0;
        for (boolean empty : new boolean[] {false, true}) {
            for (int index = 0; index < handler.size() && moved < amount; index++) {
                if (handler.getResource(index).isEmpty() == empty) {
                    moved += handler.insert(index, resource, amount - moved, transaction);
                }
            }
        }
        return moved;
    }

    /** Takes up to {@code amount} of the first resource that passes and comes out, or {@code null}. */
    @Nullable
    public static <T extends Resource> ResourceStack<T> extractFirst(ResourceHandler<T> handler, Predicate<T> filter,
            int amount, TransactionContext transaction) {
        for (int index = 0; index < handler.size(); index++) {
            T resource = handler.getResource(index);
            if (!resource.isEmpty() && filter.test(resource)) {
                int extracted = handler.extract(resource, amount, transaction);
                if (extracted > 0) {
                    return new ResourceStack<>(resource, extracted);
                }
            }
        }
        return null;
    }

    /** Moves up to {@code amount} of the first resource {@code to} takes any of, or {@code null}. */
    @Nullable
    public static <T extends Resource> ResourceStack<T> moveFirst(ResourceHandler<T> from, ResourceHandler<T> to,
            Predicate<T> filter, int amount, @Nullable TransactionContext parent) {
        for (int index = 0; index < from.size(); index++) {
            T resource = from.getResource(index);
            if (resource.isEmpty() || !filter.test(resource)) {
                continue;
            }
            int moved = move(from, to, resource, amount, parent);
            if (moved > 0) {
                return new ResourceStack<>(resource, moved);
            }
        }
        return null;
    }

    /** {@link #moveFirst}, saying only how much moved. */
    public static <T extends Resource> int move(ResourceHandler<T> from, ResourceHandler<T> to, Predicate<T> filter,
            int amount, @Nullable TransactionContext parent) {
        ResourceStack<T> moved = moveFirst(from, to, filter, amount, parent);
        return moved == null ? 0 : moved.amount();
    }

    private static <T extends Resource> int move(ResourceHandler<T> from, ResourceHandler<T> to, T resource, int amount,
            @Nullable TransactionContext parent) {
        int offered;
        int accepted;
        try (Transaction attempt = Transaction.open(parent)) {
            offered = from.extract(resource, amount, attempt);
            accepted = offered == 0 ? 0 : to.insert(resource, offered, attempt);
            if (accepted > 0 && accepted == offered) {
                attempt.commit();
                return accepted;
            }
        }
        if (accepted == 0) {
            return 0;
        }
        // Only some of it fits. A container that gives all or nothing, such as a bucket, then gives nothing.
        try (Transaction attempt = Transaction.open(parent)) {
            if (from.extract(resource, accepted, attempt) == accepted
                    && to.insert(resource, accepted, attempt) == accepted) {
                attempt.commit();
                return accepted;
            }
        }
        return 0;
    }

    private ResourceHandlerUtil() {}
}
