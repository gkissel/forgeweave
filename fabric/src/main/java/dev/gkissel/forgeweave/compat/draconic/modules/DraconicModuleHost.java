package dev.gkissel.forgeweave.compat.draconic.modules;

import dev.gkissel.forgeweave.fabric.event.IEventBus;

/** Stands in for the root project's class while Draconic Evolution has no Fabric build. */
public final class DraconicModuleHost {
    public static void register(IEventBus modBus) {}

    private DraconicModuleHost() {}
}
