package dev.gkissel.forgeweave.menu;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.caster.CastTarget;

/**
 * Client to server: the cast a player picked on an open Caster screen. It names the item and not a place in
 * the list, because a reload on the server can change the list while the click is on its way.
 */
public record SelectCastPayload(int containerId, CastTarget cast) implements CustomPacketPayload {
    public static final Type<SelectCastPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "select_cast"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SelectCastPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SelectCastPayload::containerId,
            CastTarget.STREAM_CODEC, SelectCastPayload::cast,
            SelectCastPayload::new);

    @Override
    public Type<SelectCastPayload> type() {
        return TYPE;
    }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToServer(TYPE, STREAM_CODEC, (payload, context) -> payload.handle(context.player()));
    }

    /** Returns whether the cast was selected, see {@link CasterMenu#selectCast}. */
    public boolean handle(Player player) {
        return player.containerMenu instanceof CasterMenu menu && menu.containerId == containerId && menu.selectCast(player, cast);
    }
}
