package dev.gkissel.forgeweave.fabric.item;

import java.util.concurrent.ConcurrentHashMap;

/** Something a tool can do, by name. The names are NeoForge's, so shared code finds the same ones. */
public final class ItemAbility {
    private static final ConcurrentHashMap<String, ItemAbility> ALL = new ConcurrentHashMap<>();

    private final String name;

    private ItemAbility(String name) {
        this.name = name;
    }

    /** The one ability with this name. */
    public static ItemAbility get(String name) {
        return ALL.computeIfAbsent(name, ItemAbility::new);
    }

    public String name() {
        return name;
    }

    @Override
    public String toString() {
        return "ItemAbility[" + name + "]";
    }
}
