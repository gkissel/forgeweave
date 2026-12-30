package dev.gkissel.forgeweave.fabric.loader;

import javax.annotation.Nullable;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;

/** Knows the server this game is running, if any. */
public final class ServerLifecycleHooks {
    @Nullable
    private static volatile MinecraftServer server;

    public static void install() {
        ServerLifecycleEvents.SERVER_STARTING.register(starting -> server = starting);
        ServerLifecycleEvents.SERVER_STOPPED.register(stopped -> server = null);
    }

    @Nullable
    public static MinecraftServer getCurrentServer() {
        return server;
    }

    private ServerLifecycleHooks() {}
}
