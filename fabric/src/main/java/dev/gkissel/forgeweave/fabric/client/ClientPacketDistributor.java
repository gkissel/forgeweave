package dev.gkissel.forgeweave.fabric.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The client's half of {@code PacketDistributor}, apart so that a server never loads it. */
public final class ClientPacketDistributor {
    /** A server without the mod gets nothing. */
    public static void sendToServer(CustomPacketPayload payload) {
        if (ClientPlayNetworking.canSend(payload.type())) {
            ClientPlayNetworking.send(payload);
        }
    }

    private ClientPacketDistributor() {}
}
