package dev.gkissel.forgeweave.fabric.gametest;

import dev.gkissel.forgeweave.fabric.event.EventBus;
import dev.gkissel.forgeweave.gametest.addon.ForeignGear;
import dev.gkissel.forgeweave.gametest.addon.GameTestAddon;
import dev.gkissel.forgeweave.gametest.hook.HookProbes;

/** Loads the shared test addons through the entry point an addon has on Fabric. */
public final class TestAddonEntrypoint implements Runnable {
    @Override
    public void run() {
        new GameTestAddon(EventBus.INSTANCE);
        new ForeignGear(EventBus.INSTANCE);
        // After Forgeweave's own listeners, as on NeoForge, where a mod loads after the ones it depends on.
        HookProbes.register();
    }
}
