package dev.gkissel.forgeweave.fabric.network;

import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;

import dev.gkissel.forgeweave.fabric.event.Event;

/** A client is joining, and can still be told things before its world loads. */
public final class RegisterConfigurationTasksEvent extends Event {
    private final ServerConfigurationPacketListenerImpl listener;

    public RegisterConfigurationTasksEvent(ServerConfigurationPacketListenerImpl listener) {
        this.listener = listener;
    }

    public ServerConfigurationPacketListenerImpl getListener() {
        return listener;
    }

    /** What shared code asks a joining client's connection, on top of what the game's class answers. */
    public interface Channels {
        default Connection getConnection() {
            return ((ServerConfigurationPacketListenerImpl) this).connection;
        }

        default boolean hasChannel(CustomPacketPayload.Type<?> type) {
            return ServerConfigurationNetworking.canSend((ServerConfigurationPacketListenerImpl) this, type);
        }

        default void send(CustomPacketPayload payload) {
            ServerConfigurationNetworking.send((ServerConfigurationPacketListenerImpl) this, payload);
        }
    }
}
