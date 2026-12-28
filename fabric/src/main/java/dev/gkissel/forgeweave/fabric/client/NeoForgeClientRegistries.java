package dev.gkissel.forgeweave.fabric.client;

import com.mojang.serialization.MapCodec;

import net.fabricmc.fabric.api.client.model.loading.v1.CustomUnbakedBlockStateModel;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/** Names for client things NeoForge keeps in registries and Fabric keeps elsewhere. */
public final class NeoForgeClientRegistries {
    /** The registry keys. */
    public static final class Keys {
        public static final ResourceKey<Registry<MapCodec<? extends CustomUnbakedBlockStateModel>>> BLOCK_STATE_MODEL_TYPE =
                ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("forgeweave", "block_state_model_type"));

        private Keys() {}
    }

    private NeoForgeClientRegistries() {}
}
