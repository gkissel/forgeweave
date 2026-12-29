package dev.gkissel.forgeweave.fabric.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Sends payloads to the server. One without the mod gets nothing. */
public final class ClientPacketDistributor {
    public static void sendToServer(CustomPacketPayload payload) {
        if (ClientPlayNetworking.canSend(payload.type())) {
            ClientPlayNetworking.send(payload);
        }
    }

    private ClientPacketDistributor() {}
}
