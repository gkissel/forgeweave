package dev.gkissel.forgeweave.fabric.client;

import net.fabricmc.api.ClientModInitializer;

import dev.gkissel.forgeweave.fabric.platform.ClientLoading;

/** The client half of the Fabric entry point. */
public final class ForgeweaveFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientLoading.run();
    }
}
