package dev.gkissel.forgeweave.fabric.loader;

import net.fabricmc.loader.api.FabricLoader;

/** How the game was started. */
public final class FMLEnvironment {
    public static final Dist dist = Dist.current();

    public static final boolean production = !FabricLoader.getInstance().isDevelopmentEnvironment();

    private FMLEnvironment() {}
}
