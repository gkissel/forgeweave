package dev.gkissel.forgeweave.menu;

import java.util.Arrays;
import java.util.function.Function;

import io.netty.buffer.Unpooled;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

import net.neoforged.neoforge.network.PacketDistributor;

/** Sends a player what an open screen shows, whole, but only when it is something else than last time. */
final class ViewSender<T> {
    private final StreamCodec<RegistryFriendlyByteBuf, T> codec;
    private byte[] sent = {};

    ViewSender(StreamCodec<RegistryFriendlyByteBuf, T> codec) {
        this.codec = codec;
    }

    void send(ServerPlayer player, T now, Function<T, CustomPacketPayload> payload) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), player.registryAccess(),
                player.connection.getConnectionType());
        byte[] encoded;
        try {
            codec.encode(buf, now);
            encoded = new byte[buf.readableBytes()];
            buf.readBytes(encoded);
        } finally {
            buf.release();
        }
        if (!Arrays.equals(encoded, sent)) {
            sent = encoded;
            PacketDistributor.sendToPlayer(player, payload.apply(now));
        }
    }
}
