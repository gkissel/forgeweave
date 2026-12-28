package dev.gkissel.forgeweave.fabric.registry;

import com.mojang.serialization.Codec;

import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;

import dev.gkissel.forgeweave.fabric.event.Event;

/** Asks for registries filled from datapacks. */
public final class NewDatapackRegistryEvent extends Event {
    /** Adds one that also goes to clients, written with {@code networkCodec}. */
    public <T> void worldRegistry(ResourceKey<Registry<T>> key, Codec<T> codec, Codec<T> networkCodec) {
        DynamicRegistries.registerSynced(key, codec, networkCodec);
    }
}
