package dev.gkissel.forgeweave.fabric.registry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/**
 * Registers what the mod constructor collected. The lists go in the order the game fills its own
 * registries, data components first, so that a block's factory can use a fluid, an item's a block and
 * a block entity type's both.
 */
public final class Registrations {
    private static final Map<ResourceKey<?>, List<DeferredRegister<?>>> PENDING = new LinkedHashMap<>();
    private static final Map<ResourceKey<?>, BiConsumer<Identifier, Object>> SINKS = new LinkedHashMap<>();

    /** The registries of registries. A client adds its own. */
    private static final List<Registry<? extends Registry<?>>> ROOTS = new ArrayList<>(List.of(BuiltInRegistries.REGISTRY));

    public static void addRoot(Registry<? extends Registry<?>> root) {
        ROOTS.add(root);
    }

    static void add(DeferredRegister<?> register) {
        PENDING.computeIfAbsent(register.registryKey, key -> new ArrayList<>()).add(register);
    }

    /** Says where the entries of a registry that is not a game registry on Fabric go. */
    @SuppressWarnings("unchecked")
    public static <T> void sink(ResourceKey<? extends Registry<T>> registry, BiConsumer<Identifier, T> sink) {
        SINKS.put(registry, (BiConsumer<Identifier, Object>) (BiConsumer<Identifier, ?>) sink);
    }

    /** Registers everything collected since the last call. */
    public static void run() {
        Set<ResourceKey<?>> order = new LinkedHashSet<>();
        order.add(Registries.DATA_COMPONENT_TYPE);
        order.add(Registries.ATTRIBUTE);
        ROOTS.forEach(root -> root.forEach(registry -> order.add(registry.key())));
        order.addAll(PENDING.keySet());
        for (ResourceKey<?> key : order) {
            List<DeferredRegister<?>> registers = PENDING.remove(key);
            if (registers != null) {
                registers.forEach(Registrations::register);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> void register(DeferredRegister<T> register) {
        Registry<T> registry = null;
        for (Registry<? extends Registry<?>> root : ROOTS) {
            registry = registry != null ? registry : (Registry<T>) root.getValue(register.registryKey.identifier());
        }
        if (registry != null) {
            Registry<T> target = registry;
            register.build(entry -> Registry.register(target, entry.holder().getKey(), entry.value()));
            register.aliases.forEach(target::addAlias);
            return;
        }
        BiConsumer<Identifier, Object> sink = SINKS.get(register.registryKey);
        if (sink == null) {
            throw new IllegalStateException("No registry on Fabric for " + register.registryKey);
        }
        register.build(entry -> {
            entry.bindDirect();
            sink.accept(entry.holder().getId(), entry.value());
        });
    }

    private Registrations() {}
}
