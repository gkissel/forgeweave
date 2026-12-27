package dev.gkissel.forgeweave.config;

import java.lang.reflect.Constructor;
import java.nio.file.Path;
import java.util.List;

import com.electronwill.nightconfig.core.CommentedConfig;

import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Stands the four {@code SERVER} specs up in memory at their defaults, so a unit test can flip a
 * toggle and see it honoured. Call {@link #load} before each test and {@link #unload} after it: the
 * specs are global, and every other test expects them unloaded.
 */
public final class LoadedServerConfig {

    private static final List<ModConfigSpec> SPECS = List.of(ForgeweaveConfig.GENERAL_SPEC,
            ForgeweaveConfig.CONTENT_SPEC, ForgeweaveConfig.COMPAT_SPEC, ForgeweaveConfig.WORLDGEN_SPEC);

    public static void load() throws ReflectiveOperationException {
        for (ModConfigSpec spec : SPECS) {
            load(spec);
        }
    }

    /** Stands one more spec up, such as the {@code CLIENT} one. Unload it with {@code acceptConfig(null)}. */
    public static void load(ModConfigSpec spec) throws ReflectiveOperationException {
        CommentedConfig config = CommentedConfig.inMemory();
        spec.correct(config);
        spec.acceptConfig(inMemory(config));
    }

    public static void unload() {
        SPECS.forEach(spec -> spec.acceptConfig(null));
    }

    /** FML's own config holder: package-private, and the only class its sealed interface permits. */
    private static IConfigSpec.ILoadedConfig inMemory(CommentedConfig config) throws ReflectiveOperationException {
        Constructor<?> constructor = Class.forName("net.neoforged.fml.config.LoadedConfig")
                .getDeclaredConstructor(CommentedConfig.class, Path.class, ModConfig.class);
        constructor.setAccessible(true);
        return (IConfigSpec.ILoadedConfig) constructor.newInstance(config, null, null);
    }

    private LoadedServerConfig() {}
}
