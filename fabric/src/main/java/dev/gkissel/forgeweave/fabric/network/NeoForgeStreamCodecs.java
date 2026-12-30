package dev.gkissel.forgeweave.fabric.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/** Network formats the game has no ready-made codec for. */
public final class NeoForgeStreamCodecs {
    public static <B extends FriendlyByteBuf, E extends Enum<E>> StreamCodec<B, E> enumCodec(Class<E> type) {
        return StreamCodec.of(FriendlyByteBuf::writeEnum, buffer -> buffer.readEnum(type));
    }

    private NeoForgeStreamCodecs() {}
}
