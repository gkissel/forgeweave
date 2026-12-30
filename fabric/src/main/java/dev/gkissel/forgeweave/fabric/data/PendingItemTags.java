package dev.gkissel.forgeweave.fabric.data;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import net.minecraft.resources.ResourceLocation;

/**
 * Which item tags the current datapack load filled. The game reads the tag files first and fills the tags
 * last, and until then it throws when asked what a tag holds. Recipes and advancements load in between.
 */
public final class PendingItemTags {
    /** Written by the thread that reads the tags, read by the ones that load recipes. */
    private static volatile Set<ResourceLocation> filled = Set.of();

    /** Whether the tag has no items, which is also true of a tag that does not exist. */
    public static boolean isEmpty(ResourceLocation tag) {
        return !filled.contains(tag);
    }

    /** Takes the contents of every item tag, in place of the ones from the load before. */
    public static <T> void prepared(Map<ResourceLocation, Collection<T>> tags) {
        filled = tags.entrySet().stream().filter(tag -> !tag.getValue().isEmpty()).map(Map.Entry::getKey)
                .collect(Collectors.toUnmodifiableSet());
    }

    private PendingItemTags() {}
}
