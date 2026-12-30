package dev.gkissel.forgeweave.fabric.network;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** Sends payloads to players. */
public final class PacketDistributor {
    /** A player without the mod on the other end, such as a GameTest's, gets nothing. */
    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
        if (player.connection != null && ServerPlayNetworking.canSend(player, payload.type())) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    /** Only a client calls this. */
    public static void sendToServer(CustomPacketPayload payload) {
        dev.gkissel.forgeweave.fabric.client.ClientPacketDistributor.sendToServer(payload);
    }

    private PacketDistributor() {}
}
