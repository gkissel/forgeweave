package census;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/**
 * Writes down what a running server loaded, one tab-separated line a fact, so run_loaders.sh can compare
 * the NeoForge and the Fabric server line by line. It only names vanilla classes: the same source is
 * compiled against each server.
 *
 * <p>Lines, where {@code ours} means in our namespace:
 * <ul>
 * <li>{@code entry <registry> <id>}: every entry of ours
 * <li>{@code tag <registry> <tag> <members>}: every {@code c:} tag and every one of ours
 * <li>{@code recipe <id> <type> <items each ingredient takes>}
 * <li>{@code advancement <id> <parent> <criteria>}
 * <li>{@code block <id> <properties>}
 * <li>{@code feature <biome> <step> <placed feature>}: our features in each biome
 * <li>{@code loot <table> <item> <count>}: what the four tables we add to dropped over a fixed set of seeds
 * </ul>
 */
final class Census {
    private static final String MOD = "forgeweave";
    private static final int ROLLS = 4000;

    private Census() {}

    /** The items open_gates.py listed, if this pass has them. */
    static Map<Identifier, Supplier<Item>> partnerItems() {
        String list = System.getProperty("forgeweave.census.items");
        if (list == null) {
            return Map.of();
        }
        try {
            Map<Identifier, Supplier<Item>> items = new TreeMap<>();
            for (String id : Files.readAllLines(Path.of(list))) {
                Identifier item = Identifier.parse(id);
                items.put(item, () -> new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM, item))));
            }
            return items;
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    static void write(MinecraftServer server) {
        String target = System.getProperty("forgeweave.census");
        if (target == null) {
            return;
        }
        TreeSet<String> lines = new TreeSet<>();
        Stream.concat(server.registryAccess().listRegistries(), server.reloadableRegistries().lookup().listRegistries())
                .forEach(registry -> registry(registry, lines));
        blocks(lines);
        recipes(server, lines);
        advancements(server, lines);
        features(server, lines);
        loot(server, lines);
        try {
            // Written beside the target first, so whoever waits for the file never reads half of it.
            Path file = Path.of(target);
            Path part = Path.of(target + ".part");
            Files.write(part, lines, StandardCharsets.UTF_8);
            Files.move(part, file);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static <T> void registry(HolderLookup.RegistryLookup<T> registry, Collection<String> lines) {
        String name = registry.key().identifier().toString();
        registry.listElementIds().map(ResourceKey::identifier).filter(Census::ours)
                .forEach(id -> lines.add("entry\t" + name + "\t" + id));
        registry.listTags().filter(tag -> ours(tag.key().location()) || tag.key().location().getNamespace().equals("c"))
                .forEach(tag -> lines.add("tag\t" + name + "\t" + tag.key().location() + "\t" + members(tag)));
    }

    private static boolean ours(Identifier id) {
        return id.getNamespace().equals(MOD);
    }

    private static <T> String members(HolderSet<T> set) {
        return names(set.stream());
    }

    private static <T> String names(Stream<Holder<T>> holders) {
        return holders.map(Holder::getRegisteredName).sorted().distinct().collect(Collectors.joining(","));
    }

    private static void blocks(Collection<String> lines) {
        BuiltInRegistries.BLOCK.listElements().filter(block -> ours(block.key().identifier())).forEach(block ->
                lines.add("block\t" + block.key().identifier() + "\t" + block.value().getStateDefinition()
                        .getProperties().stream().map(Census::property).sorted().collect(Collectors.joining(";"))));
    }

    private static <T extends Comparable<T>> String property(Property<T> property) {
        return property.getName() + "=" + property.getPossibleValues().stream()
                .map(property::getName).collect(Collectors.joining("|"));
    }

    private static void recipes(MinecraftServer server, Collection<String> lines) {
        server.reloadableRegistries().lookup().lookupOrThrow(Registries.RECIPE).listElements()
                .filter(recipe -> ours(recipe.key().identifier()))
                .forEach(recipe -> {
                    Recipe<?> value = recipe.value();
                    String takes = value.placementInfo().ingredients().stream()
                            .map(Ingredient::items).map(Census::names).collect(Collectors.joining(";"));
                    lines.add("recipe\t" + recipe.key().identifier() + "\t"
                            + BuiltInRegistries.RECIPE_SERIALIZER.getKey(value.getSerializer()) + "\t" + takes);
                });
    }

    private static void advancements(MinecraftServer server, Collection<String> lines) {
        server.reloadableRegistries().lookup().lookupOrThrow(Registries.ADVANCEMENT).listElements()
                .filter(advancement -> ours(advancement.key().identifier()))
                .forEach(advancement -> lines.add("advancement\t" + advancement.key().identifier() + "\t"
                        + advancement.value().parent().map(Object::toString).orElse("") + "\t"
                        + String.join(",", new TreeSet<>(advancement.value().criteria().keySet()))));
    }

    private static void features(MinecraftServer server, Collection<String> lines) {
        server.registryAccess().lookupOrThrow(Registries.BIOME).listElements().forEach(biome -> {
            var steps = biome.value().getGenerationSettings().features();
            for (int step = 0; step < steps.size(); step++) {
                int at = step;
                steps.get(step).stream().map(Holder::getRegisteredName).filter(name -> name.startsWith(MOD + ":"))
                        .forEach(name -> lines.add("feature\t" + biome.key().identifier() + "\t" + at + "\t" + name));
            }
        });
    }

    private static void loot(MinecraftServer server, Collection<String> lines) {
        ServerLevel level = server.overworld();
        for (String table : List.of("chests/desert_pyramid", "chests/jungle_temple", "chests/stronghold_crossing")) {
            roll(server, table, new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                    .create(LootContextParamSets.CHEST), lines);
        }
        var skeleton = EntityTypes.WITHER_SKELETON.create(level, EntitySpawnReason.COMMAND);
        roll(server, "entities/wither_skeleton", new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                .withParameter(LootContextParams.THIS_ENTITY, skeleton)
                .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().generic())
                .create(LootContextParamSets.ENTITY), lines);
    }

    private static void roll(MinecraftServer server, String table, LootParams params, Collection<String> lines) {
        Identifier id = Identifier.withDefaultNamespace(table);
        LootTable loot = server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
        Map<String, Integer> dropped = new TreeMap<>(Comparator.naturalOrder());
        for (int seed = 1; seed <= ROLLS; seed++) {
            for (ItemStack stack : loot.getRandomItems(params, (long) seed)) {
                dropped.merge(stack.typeHolder().getRegisteredName(), stack.getCount(), Integer::sum);
            }
        }
        dropped.forEach((item, count) -> lines.add("loot\t" + id + "\t" + item + "\t" + count));
    }
}
