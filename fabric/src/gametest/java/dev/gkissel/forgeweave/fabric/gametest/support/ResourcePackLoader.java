package dev.gkissel.forgeweave.fabric.gametest.support;

import java.nio.file.Files;
import java.util.Optional;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;

/** Finds the datapack inside a mod. */
public final class ResourcePackLoader {
    public static Optional<Pack.ResourcesSupplier> getPackFor(String modId) {
        return FabricLoader.getInstance().getModContainer(modId).stream().flatMap(mod -> mod.getRootPaths().stream())
                .filter(root -> Files.exists(root.resolve("pack.mcmeta"))).findFirst()
                .map(PathPackResources.PathResourcesSupplier::new);
    }

    private ResourcePackLoader() {}
}
