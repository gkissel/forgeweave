package dev.gkissel.forgeweave.fabric.data;

import java.util.Set;
import java.util.stream.Collectors;

import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagLoader;

/**
 * Which item tags have something in them, as of the datapack reload under way. Recipes and advancements load
 * between the moment the game has read the tags and the moment it fills them in, and until then a tag refuses
 * to say what it holds.
 */
public final class PendingItemTags {
    private static volatile Set<Identifier> filled = Set.of();

    private PendingItemTags() {}

    public static void remember(TagLoader.LoadResult<?> tags) {
        filled = tags.tags().entrySet().stream().filter(tag -> !tag.getValue().isEmpty())
                .map(tag -> tag.getKey().location()).collect(Collectors.toUnmodifiableSet());
    }

    static boolean isEmpty(Identifier tag) {
        return !filled.contains(tag);
    }
}
