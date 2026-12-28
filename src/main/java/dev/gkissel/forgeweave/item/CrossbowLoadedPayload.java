package dev.gkissel.forgeweave.item;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;

import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * Client to server, right behind the release: the crossbow in this hand was fully cranked on the player's
 * screen (issue #1655). {@link CrossbowItem#confirmLoaded} decides what that is worth.
 */
public record CrossbowLoadedPayload(boolean mainHand) implements CustomPacketPayload {
    public static final Type<CrossbowLoadedPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "crossbow_loaded"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CrossbowLoadedPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL, CrossbowLoadedPayload::mainHand, CrossbowLoadedPayload::new);

    @Override
    public Type<CrossbowLoadedPayload> type() {
        return TYPE;
    }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToServer(TYPE, STREAM_CODEC, (payload, context) -> CrossbowItem.confirmLoaded(context.player(),
                payload.mainHand ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND));
    }
}
