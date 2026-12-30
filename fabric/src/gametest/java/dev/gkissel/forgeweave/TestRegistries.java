package dev.gkissel.forgeweave;

import com.mojang.serialization.DynamicOps;

import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;

import dev.gkissel.forgeweave.fabric.loader.ServerLifecycleHooks;

/** Stands in for the root project's class, which loads registries for a test without a game. Here a server runs. */
public final class TestRegistries {
    public static HolderLookup.Provider vanilla() {
        return ServerLifecycleHooks.getCurrentServer().registryAccess();
    }

    public static <T> RegistryOps<T> ops(DynamicOps<T> format, HolderLookup.Provider registries) {
        return registries.createSerializationContext(format);
    }

    private TestRegistries() {}
}
