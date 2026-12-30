package dev.gkissel.forgeweave.fabric.loader;

import java.nio.file.Path;
import java.util.function.Supplier;

import net.fabricmc.loader.api.FabricLoader;

/** The game's folders. */
public enum FMLPaths {
    GAMEDIR(() -> FabricLoader.getInstance().getGameDir()),
    CONFIGDIR(() -> FabricLoader.getInstance().getConfigDir());

    private final Supplier<Path> path;

    FMLPaths(Supplier<Path> path) {
        this.path = path;
    }

    public Path get() {
        return path.get();
    }
}
