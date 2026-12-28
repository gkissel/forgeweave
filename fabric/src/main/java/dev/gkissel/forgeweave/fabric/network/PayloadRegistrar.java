package dev.gkissel.forgeweave.fabric.network;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Registers payloads. What a client does with one it receives is kept in {@link #CLIENT_HANDLERS} until the
 * client entry point picks it up, because a dedicated server has none of the classes for that.
 */
public final class PayloadRegistrar {
    /** A payload for clients and what they do with it. */
    public record ClientHandler<T extends CustomPacketPayload>(CustomPacketPayload.Type<T> type,
            IPayloadHandler<T> handler, boolean configuration) {}

    public static final List<ClientHandler<?>> CLIENT_HANDLERS = new ArrayList<>();

    public PayloadRegistrar optional() {
        return this; // Fabric lets anyone join and says who can receive what
    }

    public PayloadRegistrar executesOn(HandlerThread thread) {
        return this;
    }

    public <T extends CustomPacketPayload> PayloadRegistrar playToClient(CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec, IPayloadHandler<T> handler) {
        PayloadTypeRegistry.playS2C().register(type, codec);
        CLIENT_HANDLERS.add(new ClientHandler<>(type, handler, false));
        return this;
    }

    public <T extends CustomPacketPayload> PayloadRegistrar playToServer(CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec, IPayloadHandler<T> handler) {
        PayloadTypeRegistry.playC2S().register(type, codec);
        ServerPlayNetworking.registerGlobalReceiver(type, (payload, context) -> handler.handle(payload,
                new IPayloadContext(context.player(), reason -> context.player().connection.disconnect(reason))));
        return this;
    }

    /** Both ends handle it the same way. */
    public <T extends CustomPacketPayload> PayloadRegistrar playBidirectional(CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec, IPayloadHandler<T> handler) {
        return playBidirectional(type, codec, handler, handler);
    }

    public <T extends CustomPacketPayload> PayloadRegistrar playBidirectional(CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec, IPayloadHandler<T> onServer, IPayloadHandler<T> onClient) {
        playToServer(type, codec, onServer);
        return playToClient(type, codec, onClient);
    }

    public <T extends CustomPacketPayload> PayloadRegistrar configurationToClient(CustomPacketPayload.Type<T> type,
            StreamCodec<? super FriendlyByteBuf, T> codec, IPayloadHandler<T> handler) {
        PayloadTypeRegistry.configurationS2C().register(type, codec);
        CLIENT_HANDLERS.add(new ClientHandler<>(type, handler, true));
        return this;
    }
}
