package dev.gkissel.forgeweave.compat.create;

import dev.gkissel.forgeweave.fabric.event.IEventBus;

/** Stands in for the root project's class while Create has no Fabric build for 1.21.1. */
public final class ForgeweaveCreateCompat {
    public static final String MODID = "create";

    public static void register(IEventBus modBus) {}

    private ForgeweaveCreateCompat() {}
}
