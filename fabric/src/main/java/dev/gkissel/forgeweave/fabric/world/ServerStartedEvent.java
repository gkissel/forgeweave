package dev.gkissel.forgeweave.fabric.world;

import net.minecraft.server.MinecraftServer;

import dev.gkissel.forgeweave.fabric.event.Event;

/** A server is up and its world loaded. */
public final class ServerStartedEvent extends Event {
    private final MinecraftServer server;

    public ServerStartedEvent(MinecraftServer server) {
        this.server = server;
    }

    public MinecraftServer getServer() {
        return server;
    }
}
