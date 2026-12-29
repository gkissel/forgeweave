package dev.gkissel.forgeweave.fabric.item;

import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;

import dev.gkissel.forgeweave.fabric.loader.ServerLifecycleHooks;

/** Finds the loaded registries for code that is handed nothing to find them with. */
public final class CommonHooks {
    /** The registries a client got from its server. Set by the client entry point. */
    public static Supplier<@Nullable RegistryAccess> clientRegistries = () -> null;

    /** The registry of the running server, or of the server this client is on, or null when there is neither. */
    public static <T> HolderLookup.@Nullable RegistryLookup<T> resolveLookup(ResourceKey<? extends Registry<T>> key) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        // In single player the client thread asks too, and its own copy is the one that matches its stacks.
        RegistryAccess registries = server != null && server.isSameThread() ? server.registryAccess() : clientRegistries.get();
        if (registries == null && server != null) {
            registries = server.registryAccess();
        }
        return registries == null ? null : registries.lookup(key).orElse(null);
    }

    private CommonHooks() {}
}
