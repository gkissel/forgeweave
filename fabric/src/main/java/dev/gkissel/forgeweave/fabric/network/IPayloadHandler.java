package dev.gkissel.forgeweave.fabric.network;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What happens when a payload arrives. */
@FunctionalInterface
public interface IPayloadHandler<T extends CustomPacketPayload> {
    void handle(T payload, IPayloadContext context);
}
