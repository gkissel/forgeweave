package dev.gkissel.forgeweave.fabric.world;

import io.netty.buffer.Unpooled;

import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

import dev.gkissel.forgeweave.fabric.network.PacketDistributor;

/** Sends what an {@link IEntityWithComplexSpawn} has to say to each player who starts to see it. */
public record SpawnData(int entityId, byte[] data) implements CustomPacketPayload {
    public static final Type<SpawnData> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("forgeweave", "spawn_data"));
    private static final StreamCodec<RegistryFriendlyByteBuf, SpawnData> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SpawnData::entityId, ByteBufCodecs.BYTE_ARRAY, SpawnData::data, SpawnData::new);

    public static void install() {
        PayloadTypeRegistry.playS2C().register(TYPE, CODEC);
        EntityTrackingEvents.START_TRACKING.register((entity, player) -> {
            if (entity instanceof IEntityWithComplexSpawn complex) {
                RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), entity.registryAccess());
                complex.writeSpawnData(buffer);
                byte[] data = new byte[buffer.readableBytes()];
                buffer.readBytes(data);
                PacketDistributor.sendToPlayer(player, new SpawnData(entity.getId(), data));
            }
        });
    }

    @Override
    public Type<SpawnData> type() {
        return TYPE;
    }

    /** Gives the data to the entity it is about. */
    public void apply(Entity entity) {
        if (entity instanceof IEntityWithComplexSpawn complex) {
            complex.readSpawnData(new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(data), entity.registryAccess()));
        }
    }
}
