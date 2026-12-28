package dev.gkissel.forgeweave.fabric.network;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

/** Added to {@code ServerGamePacketListenerImpl}: what the player's client can receive. */
public interface PlayChannels {
    default boolean hasChannel(CustomPacketPayload.Type<?> type) {
        return ServerPlayNetworking.canSend((ServerGamePacketListenerImpl) this, type);
    }
}
