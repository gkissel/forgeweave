package dev.gkissel.forgeweave.fabric.loader;

import java.util.Optional;

import net.fabricmc.loader.api.FabricLoader;

/** Asks which mods are installed. */
public final class ModList {
    private static final ModList INSTANCE = new ModList();
    private final ModContainer forgeweave = new ModContainer("forgeweave");

    public static ModList get() {
        return INSTANCE;
    }

    public boolean isLoaded(String modId) {
        return FabricLoader.getInstance().isModLoaded(modId);
    }

    /** Only Forgeweave's own container has anything on it. */
    public Optional<ModContainer> getModContainerById(String modId) {
        return modId.equals(forgeweave.getModId()) ? Optional.of(forgeweave) : Optional.empty();
    }

    public ModContainer forgeweave() {
        return forgeweave;
    }

    private ModList() {}
}
