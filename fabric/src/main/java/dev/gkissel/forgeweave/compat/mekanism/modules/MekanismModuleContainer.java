package dev.gkissel.forgeweave.compat.mekanism.modules;

import dev.gkissel.forgeweave.fabric.event.IEventBus;

/** Stands in for the root project's class while Mekanism has no Fabric build. */
public final class MekanismModuleContainer {
    public static void register(IEventBus modBus) {}

    private MekanismModuleContainer() {}
}
