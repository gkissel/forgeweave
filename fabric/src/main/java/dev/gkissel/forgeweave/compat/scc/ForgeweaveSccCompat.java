package dev.gkissel.forgeweave.compat.scc;

import dev.gkissel.forgeweave.fabric.event.IEventBus;

/** Stands in for the root project's class, whose partner is a NeoForge mod. */
public final class ForgeweaveSccCompat {
    public static void register(IEventBus modBus) {}

    private ForgeweaveSccCompat() {}
}
