package dev.gkissel.forgeweave.menu;

import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.caster.CastTarget;

/** Server to client: every cast an open Caster screen can offer, in order. */
public record CasterCastsPayload(int containerId, List<CastTarget> casts) implements CustomPacketPayload {
    public static final Type<CasterCastsPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "caster_casts"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CasterCastsPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CasterCastsPayload::containerId,
            CastTarget.STREAM_CODEC.apply(ByteBufCodecs.list()), CasterCastsPayload::casts,
            CasterCastsPayload::new);

    @Override
    public Type<CasterCastsPayload> type() {
        return TYPE;
    }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToClient(TYPE, STREAM_CODEC, (payload, context) -> {
            if (context.player().containerMenu instanceof CasterMenu menu && menu.containerId == payload.containerId()) {
                menu.setCasts(payload.casts());
            }
        });
    }
}
