package dev.gkissel.forgeweave.fabric.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.annotation.Nullable;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.core.file.FileNotFoundAction;
import com.electronwill.nightconfig.core.io.ParsingException;
import com.electronwill.nightconfig.core.io.WritingMode;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.mojang.logging.LogUtils;

import org.slf4j.Logger;

import net.fabricmc.loader.api.FabricLoader;

import dev.gkissel.forgeweave.fabric.event.EventBus;

/**
 * One config file. {@link ConfigSync} drives the {@link Type#SERVER} ones: they load when a server
 * starts, and a client playing on someone else's server uses that server's values.
 */
public final class ModConfig {
    private static final Logger LOGGER = LogUtils.getLogger();
    static final List<ModConfig> ALL = new CopyOnWriteArrayList<>();

    /** When a file loads and whose values count. */
    public enum Type {
        /** Read as soon as it is registered. */
        STARTUP,
        /** Read once the mod is set up, on a client only. */
        CLIENT,
        /** Read when a server starts. The server's values also go to its players. */
        SERVER;

        public String extension() {
            return this == SERVER ? "server" : name().toLowerCase(Locale.ROOT);
        }
    }

    private final Type type;
    private final ModConfigSpec spec;
    private final String fileName;
    private final String modId;
    private final Path path;
    /** When the file was last read or written here, to notice an edit. */
    @Nullable
    private FileTime seen;
    private boolean remote;

    private ModConfig(Type type, ModConfigSpec spec, String fileName, String modId) {
        this.type = type;
        this.spec = spec;
        this.fileName = fileName;
        this.modId = modId;
        path = FabricLoader.getInstance().getConfigDir().resolve(fileName);
        spec.saveWith(this::write);
    }

    public static void register(Type type, ModConfigSpec spec, String fileName, String modId) {
        ModConfig config = new ModConfig(type, spec, fileName, modId);
        ALL.add(config);
        if (type == Type.STARTUP) {
            config.read(true);
        }
    }

    /** The files of a mod, in the order it registered them. */
    public static List<ModConfig> of(String modId) {
        return ALL.stream().filter(config -> config.modId.equals(modId)).toList();
    }

    /** Whether the player may change the values: they are loaded, and nobody else's. */
    public boolean isEditable() {
        return spec.isLoaded() && !remote;
    }

    /** Writes what the config screen changed, and tells the mod as an edit of the file would. */
    public void saveChanges() {
        if (isEditable()) {
            write();
            EventBus.INSTANCE.post(new ModConfigEvent.Reloading(this));
        }
    }

    public Type getType() {
        return type;
    }

    public ModConfigSpec getSpec() {
        return spec;
    }

    public String getFileName() {
        return fileName;
    }

    public String getModId() {
        return modId;
    }

    /** Whether the values came from the server the player is on. */
    boolean isRemote() {
        return remote;
    }

    /** Reads the file, writing it first if it is missing or holds something that is not allowed. */
    void read(boolean first) {
        UnmodifiableConfig file = null;
        if (Files.exists(path)) {
            try {
                file = TomlFormat.instance().createParser().parse(path, FileNotFoundAction.THROW_ERROR);
            } catch (ParsingException broken) {
                if (!first) {
                    LOGGER.warn("{} cannot be read, so its last values stay: {}", path, broken.getMessage());
                    seen = modified();
                    return;
                }
                Path backup = path.resolveSibling(path.getFileName() + ".bak");
                LOGGER.error("{} cannot be read. It moves to {} and a new one is written.", path, backup, broken);
                try {
                    Files.move(path, backup, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException failure) {
                    LOGGER.error("Could not move {}", path, failure);
                }
            }
        }
        remote = false;
        if (spec.load(file)) {
            write();
        }
        seen = modified();
        EventBus.INSTANCE.post(first ? new ModConfigEvent.Loading(this) : new ModConfigEvent.Reloading(this));
    }

    /** Reads the file again if someone edited it. */
    void readIfEdited() {
        if (spec.isLoaded() && !remote && seen != null && !seen.equals(modified()) && Files.exists(path)) {
            read(false);
        }
    }

    /** Uses the values a server sent. */
    void acceptRemote(String toml) {
        spec.load(TomlFormat.instance().createParser().parse(toml));
        remote = true;
        EventBus.INSTANCE.post(new ModConfigEvent.Loading(this));
    }

    void unload() {
        if (spec.isLoaded()) {
            spec.unload();
            remote = false;
            EventBus.INSTANCE.post(new ModConfigEvent.Unloading(this));
        }
    }

    String asText() {
        return TomlFormat.instance().createWriter().writeToString(spec.contents());
    }

    private void write() {
        if (remote) {
            return; // someone else's values never go into this player's file
        }
        try {
            Files.createDirectories(path.getParent());
        } catch (IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
        TomlFormat.instance().createWriter().write(spec.contents(), path, WritingMode.REPLACE_ATOMIC);
        seen = modified();
    }

    @Nullable
    private FileTime modified() {
        try {
            return Files.getLastModifiedTime(path);
        } catch (IOException missing) {
            return null;
        }
    }
}
