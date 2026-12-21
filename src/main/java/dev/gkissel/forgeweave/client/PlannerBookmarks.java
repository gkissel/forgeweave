package dev.gkissel.forgeweave.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.chat.Component;

import net.neoforged.fml.loading.FMLPaths;

import dev.gkissel.forgeweave.planner.Blueprint;

/**
 * The planner's saved builds and the one pinned to the station screens (issue #1240). Client-only
 * and per installation, not per world, so a plan made in one world is there in the next: one JSON
 * file in the config folder holding each bookmark's name and share code. A code is kept rather than
 * a parsed plan so a bookmark whose material left the modpack still lists, and only fails, with the
 * planner's usual message, when it is opened.
 */
public final class PlannerBookmarks {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String FILE = "forgeweave-blueprints.json";
    /** The longest name the planner's name box takes. */
    static final int NAME_MAX_LENGTH = 32;

    public record Bookmark(String name, String code) {
        static final Codec<Bookmark> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("name").forGetter(Bookmark::name),
                Codec.STRING.fieldOf("code").forGetter(Bookmark::code))
                .apply(instance, Bookmark::new));
    }

    /** A bookmark with its plan, or with {@code null} and the reason this world cannot open it. */
    record Opened(Bookmark bookmark, @Nullable Blueprint plan, Component problem) {}

    private record Saved(List<Bookmark> bookmarks, Optional<String> pinned) {
        static final Codec<Saved> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Bookmark.CODEC.listOf().fieldOf("bookmarks").forGetter(Saved::bookmarks),
                Codec.STRING.optionalFieldOf("pinned").forGetter(Saved::pinned))
                .apply(instance, Saved::new));
    }

    @Nullable
    private static Saved saved;

    private PlannerBookmarks() {}

    public static List<Bookmark> all() {
        return load().bookmarks();
    }

    static List<Opened> opened(Blueprint.Ids ids) {
        List<Opened> opened = new ArrayList<>();
        for (Bookmark bookmark : all()) {
            try {
                opened.add(new Opened(bookmark, Blueprint.decode(bookmark.code(), ids), Component.empty()));
            } catch (Blueprint.InvalidCode e) {
                opened.add(new Opened(bookmark, null, e.reason()));
            }
        }
        return List.copyOf(opened);
    }

    /** The pinned blueprint's code, if one is pinned. */
    public static Optional<String> pinned() {
        return load().pinned();
    }

    /**
     * Saves {@code code} under {@code name} and returns the name it was saved as. Saving never replaces
     * another bookmark (issue #1341): a taken name gets the first free " (2)", " (3)" and so on, so two
     * Iron Broadswords saved under their default name both stay. Saving the same code under the same
     * name again adds nothing.
     */
    public static String add(String name, String code) {
        List<Bookmark> bookmarks = new ArrayList<>(all());
        if (bookmarks.contains(new Bookmark(name, code))) {
            return name;
        }
        String unique = uniqueName(name, bookmarks.stream().map(Bookmark::name).toList());
        bookmarks.add(new Bookmark(unique, code));
        store(new Saved(List.copyOf(bookmarks), pinned()));
        return unique;
    }

    /**
     * {@code name} if no name in {@code taken} matches it, else the first free "name (n)" from 2 up, with
     * the name cut short when the number would push it past the name box's limit.
     */
    static String uniqueName(String name, Collection<String> taken) {
        if (!taken.contains(name)) {
            return name;
        }
        for (int n = 2; ; n++) {
            String suffix = " (" + n + ")";
            String base = name.length() + suffix.length() > NAME_MAX_LENGTH
                    ? name.substring(0, Math.max(0, NAME_MAX_LENGTH - suffix.length())).stripTrailing()
                    : name;
            String candidate = base + suffix;
            if (!taken.contains(candidate)) {
                return candidate;
            }
        }
    }

    public static void remove(Bookmark bookmark) {
        List<Bookmark> bookmarks = new ArrayList<>(all());
        bookmarks.remove(bookmark);
        store(new Saved(List.copyOf(bookmarks), pinned()));
    }

    /** Pins {@code code} to the station screens, or unpins with {@code null}. */
    public static void pin(@Nullable String code) {
        store(new Saved(all(), Optional.ofNullable(code)));
    }

    /** Forgets everything; only the screenshot harness, which runs in a game directory of its own, does this. */
    static void clear() {
        store(new Saved(List.of(), Optional.empty()));
    }

    private static Path path() {
        return FMLPaths.CONFIGDIR.get().resolve(FILE);
    }

    private static Saved load() {
        if (saved == null) {
            saved = read(path());
        }
        return saved;
    }

    private static Saved read(Path path) {
        Saved empty = new Saved(List.of(), Optional.empty());
        if (!Files.exists(path)) {
            return empty;
        }
        try {
            return Saved.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(path)))
                    .resultOrPartial(error -> LOGGER.warn("Ignoring unreadable {}: {}", path, error))
                    .orElse(empty);
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Ignoring unreadable {}", path, e);
            return empty;
        }
    }

    private static void store(Saved next) {
        saved = next;
        Saved.CODEC.encodeStart(JsonOps.INSTANCE, next).ifSuccess(json -> {
            try {
                Files.writeString(path(), json.toString(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                LOGGER.warn("Could not save {}", path(), e);
            }
        });
    }
}
