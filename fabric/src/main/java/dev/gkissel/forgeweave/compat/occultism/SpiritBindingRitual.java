package dev.gkissel.forgeweave.compat.occultism;

import dev.gkissel.forgeweave.fabric.event.IEventBus;

/** Stands in for the root project's class while Occultism has no Fabric build. */
final class SpiritBindingRitual {
    static void register(IEventBus modBus) {}

    private SpiritBindingRitual() {}
}
