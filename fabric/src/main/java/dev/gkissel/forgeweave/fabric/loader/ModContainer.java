package dev.gkissel.forgeweave.fabric.loader;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import dev.gkissel.forgeweave.fabric.config.ModConfig;
import dev.gkissel.forgeweave.fabric.config.ModConfigSpec;

/** What Forgeweave hangs on its own mod: its config files and its config screen. */
public final class ModContainer {
    private final String modId;
    private final Map<Class<?>, Object> extensionPoints = new HashMap<>();

    public ModContainer(String modId) {
        this.modId = modId;
    }

    public String getModId() {
        return modId;
    }

    public void registerConfig(ModConfig.Type type, ModConfigSpec spec) {
        registerConfig(type, spec, modId + "-" + type.extension() + ".toml");
    }

    public void registerConfig(ModConfig.Type type, ModConfigSpec spec, String fileName) {
        ModConfig.register(type, spec, fileName, modId);
    }

    public <T> void registerExtensionPoint(Class<T> point, T extension) {
        extensionPoints.put(point, extension);
    }

    public <T> void registerExtensionPoint(Class<T> point, Supplier<T> extension) {
        registerExtensionPoint(point, extension.get());
    }

    public <T> Optional<T> getCustomExtension(Class<T> point) {
        return Optional.ofNullable(point.cast(extensionPoints.get(point)));
    }
}
