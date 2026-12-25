package dev.gkissel.forgeweave.menu;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.caster.CasterView;

/** Server to client: what an open Caster screen shows beyond its slots. */
public record CasterViewPayload(int containerId, CasterView view) implements CustomPacketPayload {
    public static final Type<CasterViewPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "caster_view"));

    private static final StreamCodec<RegistryFriendlyByteBuf, CasterViewPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CasterViewPayload::containerId,
            CasterView.STREAM_CODEC, CasterViewPayload::view,
            CasterViewPayload::new);

    @Override
    public Type<CasterViewPayload> type() {
        return TYPE;
    }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToClient(TYPE, STREAM_CODEC, (payload, context) -> {
            if (context.player().containerMenu instanceof SearedCasterMenu menu && menu.containerId == payload.containerId()) {
                menu.setView(payload.view());
            }
        });
    }
}
