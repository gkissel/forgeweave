package dev.gkissel.forgeweave.fabric.network;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

/** Knows what the other end can receive. */
public final class NetworkRegistry {
    public static boolean hasChannel(ServerGamePacketListenerImpl connection, Identifier channel) {
        return ServerPlayNetworking.canSend(connection, channel);
    }

    private NetworkRegistry() {}
}
