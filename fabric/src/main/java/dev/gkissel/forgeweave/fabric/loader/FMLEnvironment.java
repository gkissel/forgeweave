package dev.gkissel.forgeweave.fabric.loader;

import net.fabricmc.loader.api.FabricLoader;

/** How the game was started. */
public final class FMLEnvironment {
    public static Dist getDist() {
        return Dist.current();
    }

    public static boolean isProduction() {
        return !FabricLoader.getInstance().isDevelopmentEnvironment();
    }

    private FMLEnvironment() {}
}
