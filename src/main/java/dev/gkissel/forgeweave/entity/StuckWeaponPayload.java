package dev.gkissel.forgeweave.entity;

import org.joml.Vector3f;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * Tells a client that a thrown weapon was used up in a body, for it to draw there ({@link StuckWeapons}). It
 * names the weapon by its entity, which the client still has when this arrives, so no item is sent.
 */
public record StuckWeaponPayload(int body, int weapon, Vector3f at, Vector3f along) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<StuckWeaponPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "stuck_weapon"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StuckWeaponPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StuckWeaponPayload::body,
            ByteBufCodecs.VAR_INT, StuckWeaponPayload::weapon,
            ByteBufCodecs.VECTOR3F, StuckWeaponPayload::at,
            ByteBufCodecs.VECTOR3F, StuckWeaponPayload::along,
            StuckWeaponPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** Registered from {@code Forgeweave}'s {@code RegisterPayloadHandlersEvent} listener. */
    public static void register(PayloadRegistrar registrar) {
        registrar.playToClient(TYPE, STREAM_CODEC, (payload, context) -> payload.show(context.player().level()));
    }

    /** To everybody who has the body's chunk. A client without this channel, such as a GameTest's player, is left out. */
    static void send(ServerLevel level, ThrownAmmoEntity weapon, LivingEntity body, HitPlace place) {
        StuckWeaponPayload payload = new StuckWeaponPayload(body.getId(), weapon.getId(), place.at(), place.along());
        for (ServerPlayer player : level.getChunkSource().chunkMap.getPlayers(body.chunkPosition(), false)) {
            if (player.connection.hasChannel(TYPE)) {
                PacketDistributor.sendToPlayer(player, payload);
            }
        }
    }

    /** Public so that a test can receive one. */
    public void show(Level level) {
        if (level.getEntity(body) instanceof LivingEntity living && level.getEntity(weapon) instanceof ThrownAmmoEntity thrown) {
            StuckWeapons.add(living, thrown.ammo().copy(), new HitPlace(at, along));
        }
    }
}
