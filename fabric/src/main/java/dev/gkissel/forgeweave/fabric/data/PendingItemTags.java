package dev.gkissel.forgeweave.fabric.data;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;

/**
 * Which item tags the current datapack load filled. The game reads the tag files first and fills the tags
 * last, and until then it throws when asked what a tag holds. Recipes and advancements load in between.
 */
public final class PendingItemTags {
    /** Written by the thread that reads the tags, read by the ones that load recipes. */
    private static volatile Set<Identifier> filled = Set.of();

    /** Whether the tag has no items, which is also true of a tag that does not exist. */
    public static boolean isEmpty(Identifier tag) {
        return !filled.contains(tag);
    }

    /** Takes the contents of every item tag, in place of the ones from the load before. */
    public static <T> void prepared(Map<TagKey<T>, List<Holder<T>>> tags) {
        filled = tags.entrySet().stream().filter(tag -> !tag.getValue().isEmpty())
                .map(tag -> tag.getKey().location()).collect(Collectors.toUnmodifiableSet());
    }

    private PendingItemTags() {}
}
