package dev.gkissel.forgeweave.fabric.client;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.annotation.Nullable;

/**
 * A constant of ours in one of the game's enums. The mixin {@code ArmPoseMixin} adds the constants, in the
 * order their proxies are listed there, and {@link #getValue()} finds the one a proxy stands for by the class
 * that made it.
 */
public final class EnumProxy<E extends Enum<E>> {
    private static final List<EnumProxy<?>> ALL = new CopyOnWriteArrayList<>();

    private final Class<E> type;
    private final Object[] arguments;
    @Nullable
    private E value;

    public EnumProxy(Class<E> type, Object... arguments) {
        this.type = type;
        this.arguments = arguments;
        ALL.add(this);
    }

    /** Ties the proxy to the constant called {@code name}. */
    public void bind(String name) {
        value = Enum.valueOf(type, name);
    }

    public E getValue() {
        if (value == null) {
            throw new IllegalStateException("Not bound to a constant of " + type.getName());
        }
        return value;
    }

    /** The transformer of the pose {@code constant}, when it is one of ours. */
    @Nullable
    public static IArmPoseTransformer transformer(Enum<?> constant) {
        for (EnumProxy<?> proxy : ALL) {
            if (proxy.value == constant && proxy.arguments[proxy.arguments.length - 1] instanceof IArmPoseTransformer transformer) {
                return transformer;
            }
        }
        return null;
    }
}
