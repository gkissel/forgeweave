package dev.gkissel.forgeweave.menu;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.caster.CasterHubView;

/** Server to client: what an open Caster Hub screen shows. */
public record CasterHubViewPayload(int containerId, CasterHubView view) implements CustomPacketPayload {
    public static final Type<CasterHubViewPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "caster_hub_view"));

    private static final StreamCodec<RegistryFriendlyByteBuf, CasterHubViewPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CasterHubViewPayload::containerId,
            CasterHubView.STREAM_CODEC, CasterHubViewPayload::view,
            CasterHubViewPayload::new);

    @Override
    public Type<CasterHubViewPayload> type() {
        return TYPE;
    }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToClient(TYPE, STREAM_CODEC, (payload, context) -> {
            if (context.player().containerMenu instanceof CasterHubMenu menu && menu.containerId == payload.containerId()) {
                menu.setView(payload.view());
            }
        });
    }
}
