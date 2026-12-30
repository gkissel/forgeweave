package dev.gkissel.forgeweave.fabric.world;

import net.minecraft.network.RegistryFriendlyByteBuf;

/** An entity that tells clients more than its type and place when it appears. See {@code SpawnData}. */
public interface IEntityWithComplexSpawn {
    void writeSpawnData(RegistryFriendlyByteBuf buffer);

    void readSpawnData(RegistryFriendlyByteBuf buffer);
}
