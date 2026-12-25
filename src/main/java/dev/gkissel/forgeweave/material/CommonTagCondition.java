package dev.gkissel.forgeweave.material;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;

import org.slf4j.Logger;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagFile;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;

import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforgespi.language.IModFileInfo;

/**
 * Issue #1250: passes when an installed mod puts a registered item in any of the given item tags:
 * {@code {"type": "forgeweave:common_tag_filled", "tags": ["c:ingots/lead"]}}. It is the open-ended
 * branch of a shared metal's gate, so lead works with any mod that tags a lead ingot and not only with
 * the providers the gate names.
 *
 * <p>{@code neoforge:tag_empty} cannot do this. Materials and smeltery recipes are datapack registries,
 * which load before item tags bind, and NeoForge throws when a condition asks for a tag there ({@link
 * ICondition.IContext#TAGS_INVALID}). The item registry is complete by then, so this reads the tag
 * files the installed mods ship and resolves them against it. Finding the file is not enough: some
 * libraries ship empty ones for metals they do not add (Lodestone has {@code c:ingots/lead}).
 *
 * <p>ponytail: this sees mod files only. An ingot tagged by a world datapack or a KubeJS script does not
 * open the gate, because no resource manager reaches a condition. Once a mod opens it, items those
 * add to the tags melt like any other, since the recipes match on the real tags. NeoForge's tag
 * {@code remove} lists are ignored too.
 */
public record CommonTagCondition(List<ResourceLocation> tags) implements ICondition {

    public static final MapCodec<CommonTagCondition> CODEC = ExtraCodecs.nonEmptyList(ResourceLocation.CODEC.listOf())
            .fieldOf("tags").xmap(CommonTagCondition::new, CommonTagCondition::tags);

    /**
     * Items a mod tags as one metal that Forgeweave melts as another. Extreme Reactors puts its blutonium
     * in {@code c:ingots/plutonium} (issue #1277), but blutonium has a fluid of its own, so it must not
     * supply plutonium or come out of a plutonium cast.
     */
    private static final Map<ResourceLocation, ResourceLocation> OTHER_METALS = Map.of(
            ResourceLocation.parse("c:ingots/plutonium"), ResourceLocation.parse("bigreactors:blutonium_ingot"));

    private static final String LAST_RESORT = "eternalores";

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Mod files and the item registry are both fixed before anything can ask, so one read is enough. */
    private static final Map<ResourceLocation, List<Item>> CACHE = new ConcurrentHashMap<>();

    @Override
    public boolean test(IContext context) {
        return !items(tags).isEmpty();
    }

    @Override
    public MapCodec<? extends ICondition> codec() {
        return CODEC;
    }

    /** Every registered item the installed mods put in {@code tags}: tags in order, items by id within one. */
    public static List<Item> items(List<ResourceLocation> tags) {
        return tags.stream()
                .flatMap(tag -> CACHE.computeIfAbsent(tag, key -> resolve(key, CommonTagCondition::modTagFiles)).stream())
                .distinct()
                .toList();
    }

    /**
     * The one item a casting row pours for {@code tags}: the first from the earliest mod in {@code prefer},
     * else the first by id. Mods that also supply the metal's ingot come before mods that only decorate it,
     * since Chisel puts its patterned lead blocks in {@code c:storage_blocks/lead} too. Eternal Ores comes
     * after its equals, because it only repeats metals the other mods already add.
     */
    public static Optional<Item> pick(List<ResourceLocation> tags, List<String> prefer) {
        Set<String> suppliers = items(tags.stream()
                .map(tag -> tag.withPath(path -> "ingots/" + path.substring(path.indexOf('/') + 1))).toList()).stream()
                .map(CommonTagCondition::mod).collect(Collectors.toSet());
        return first(items(tags), prefer, suppliers);
    }

    /** Package-private for tests. */
    static Optional<Item> first(List<Item> items, List<String> prefer, Set<String> suppliers) {
        return items.stream().sorted(Comparator
                .<Item>comparingInt(item -> prefer.contains(mod(item)) ? prefer.indexOf(mod(item)) : prefer.size())
                .thenComparing(item -> !suppliers.contains(mod(item)))
                .thenComparing(item -> mod(item).equals(LAST_RESORT))).findFirst();
    }

    private static String mod(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).getNamespace();
    }

    /** Package-private, with the files passed in, so a test needs no mod jars. */
    static List<Item> resolve(ResourceLocation tag, Function<ResourceLocation, List<TagFile>> files) {
        Set<Item> found = new TreeSet<>(Comparator.comparing(BuiltInRegistries.ITEM::getKey));
        collect(tag, files, new HashSet<>(), found);
        found.removeIf(item -> isOtherMetal(tag, BuiltInRegistries.ITEM.getKey(item)));
        return List.copyOf(found);
    }

    /** Package-private for tests, which have no Extreme Reactors item to resolve. */
    static boolean isOtherMetal(ResourceLocation tag, ResourceLocation item) {
        return item.equals(OTHER_METALS.get(tag));
    }

    private static void collect(ResourceLocation tag, Function<ResourceLocation, List<TagFile>> files,
            Set<ResourceLocation> visited, Set<Item> found) {
        if (!visited.add(tag)) {
            return;
        }
        TagEntry.Lookup<Item> lookup = new TagEntry.Lookup<>() {
            @Override
            public Item element(ResourceLocation id) {
                return BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            }

            @Override
            public Collection<Item> tag(ResourceLocation id) {
                collect(id, files, visited, found);
                return List.of();
            }
        };
        for (TagFile file : files.apply(tag)) {
            file.entries().forEach(entry -> entry.build(lookup, found::add));
        }
    }

    private static List<TagFile> modTagFiles(ResourceLocation tag) {
        List<TagFile> files = new ArrayList<>();
        for (IModFileInfo mod : ModList.get().getModFiles()) {
            Path path = mod.getFile().findResource("data", tag.getNamespace(), "tags", "item", tag.getPath() + ".json");
            if (!Files.isRegularFile(path)) {
                continue;
            }
            try (Reader reader = Files.newBufferedReader(path)) {
                files.add(TagFile.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader))
                        .getOrThrow(JsonParseException::new));
            } catch (IOException | JsonParseException failure) {
                // Not Forgeweave's file: vanilla's own tag loader reports it as an error later.
                LOGGER.debug("Skipping unreadable tag {} in {}", tag, mod.getFile().getFileName(), failure);
            }
        }
        return files;
    }
}
