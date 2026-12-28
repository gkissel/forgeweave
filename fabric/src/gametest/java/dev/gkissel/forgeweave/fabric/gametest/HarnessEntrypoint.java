package dev.gkissel.forgeweave.fabric.gametest;

import net.fabricmc.api.ClientModInitializer;

import dev.gkissel.forgeweave.client.ScreenshotHarness;
import dev.gkissel.forgeweave.fabric.event.EventBus;

/** Starts the root project's screenshot harness, which does nothing unless its run asks for it. */
public final class HarnessEntrypoint implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EventBus.INSTANCE.register(ScreenshotHarness.class);
    }
}
