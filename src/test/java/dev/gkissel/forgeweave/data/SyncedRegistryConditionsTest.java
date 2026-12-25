package dev.gkissel.forgeweave.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.TagKey;

import net.neoforged.neoforge.common.conditions.ICondition;

/**
 * Conditions in the registries a server syncs to its clients must not need a condition context.
 *
 * <p>A client that joins a server reads the entries of a mod both sides have from its own jar, and NeoForge
 * tests their conditions with {@link ICondition.IContext#EMPTY}: no registries and no tags. Version 1.2.0
 * gated materials and smeltery recipes with {@code neoforge:registered}, which reads the context, so on a
 * dedicated server with AE2, Refined Storage and EnderIO the client had 80 of 93 materials and 3661 of 4407
 * casting recipes. Such files use {@code forgeweave:item_registered} now. The list of registries comes
 * from the game, so a new synced registry is covered without touching this test.
 */
class SyncedRegistryConditionsTest {

    /** What a server has when it loads a datapack registry: the built-in registries, and no tags yet. */
    private static final ICondition.IContext SERVER = new ICondition.IContext() {
        @Override
        public <T> boolean isTagLoaded(TagKey<T> key) {
            return ICondition.IContext.TAGS_INVALID.isTagLoaded(key);
        }

        @Override
        public <T> Collection<Holder<T>> getTag(TagKey<T> key) {
            return ICondition.IContext.TAGS_INVALID.getTag(key);
        }

        @Override
        public HolderGetter.Provider registries() {
            return RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        }
    };

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void noFileOfASyncedRegistryUsesNeoForgesRegistered() throws IOException {
        List<String> wrong = new ArrayList<>();
        conditions().forEach((leaf, file) -> {
            if (leaf.contains("\"neoforge:registered\"")) {
                wrong.add(leaf + " in " + file);
            }
        });
        assertEquals(List.of(), wrong, "a joining client drops these entries, use forgeweave:item_registered");
    }

    /**
     * Every condition those files hold gives a client the answer it gives the server. Few of the mods they
     * name are here, and an absent item is absent on both sides, so each value is also swapped for an item
     * that exists.
     */
    @Test
    void everyConditionOfASyncedRegistryAnswersTheSameWithoutAContext() throws IOException {
        List<String> wrong = new ArrayList<>();
        conditions().forEach((leaf, file) -> {
            JsonObject json = JsonParser.parseString(leaf).getAsJsonObject();
            wrong.addAll(differences(json, file));
            if (json.has("value")) {
                json.addProperty("value", "minecraft:iron_ingot");
                wrong.addAll(differences(json, file));
            }
        });
        assertEquals(List.of(), wrong);
    }

    /** The comparison above does notice a condition that reads the context, or one that asks for a tag. */
    @Test
    void aConditionThatReadsTheContextIsNoticed() {
        assertTrue(differs(new ICondition() {
            @Override
            public boolean test(IContext context) {
                return context.registries().lookup(Registries.ITEM).isPresent();
            }

            @Override
            public MapCodec<? extends ICondition> codec() {
                throw new UnsupportedOperationException();
            }
        }));
        assertTrue(differs(parse(JsonParser.parseString(
                "{\"type\": \"neoforge:tag_empty\", \"tag\": \"c:ingots/iron\"}"))));
    }

    private static List<String> differences(JsonObject json, Path file) {
        return differs(parse(json)) ? List.of(json + " in " + file) : List.of();
    }

    private static boolean differs(ICondition condition) {
        try {
            return condition.test(SERVER) != condition.test(ICondition.IContext.EMPTY);
        } catch (UnsupportedOperationException tagsAreNotLoaded) {
            return true;
        }
    }

    private static ICondition parse(JsonElement json) {
        return ICondition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
    }

    /** Each different condition in the files of every synced registry, combinators taken apart, and one file that has it. */
    private static Map<String, Path> conditions() throws IOException {
        Set<String> folders = RegistryDataLoader.SYNCHRONIZED_REGISTRIES.stream()
                .map(registry -> Registries.elementsDirPath(registry.key())).collect(Collectors.toSet());
        assertTrue(folders.containsAll(Set.of("forgeweave/material", "forgeweave/casting_recipe",
                "forgeweave/melting_recipe", "forgeweave/modifier_recipe")), "synced registries: " + folders);
        Map<String, Path> found = new TreeMap<>();
        Set<String> gated = new HashSet<>();
        for (Path root : ConditionTypesTest.resourceRoots()) {
            try (Stream<Path> files = Files.walk(root)) {
                for (Path file : files.filter(path -> path.toString().endsWith(".json")).toList()) {
                    String folder = registryFolder(root.relativize(file), folders);
                    if (folder == null) {
                        continue;
                    }
                    JsonArray conditions = JsonParser.parseString(Files.readString(file)).getAsJsonObject()
                            .getAsJsonArray("neoforge:conditions");
                    if (conditions != null) {
                        gated.add(folder);
                        conditions.forEach(condition -> collect(condition.getAsJsonObject(), file, found));
                    }
                }
            }
        }
        assertTrue(gated.contains("forgeweave/material") && gated.contains("forgeweave/casting_recipe")
                && found.size() > 100, "non-vacuity: " + found.size() + " conditions in " + gated);
        return found;
    }

    /** The synced registry a file belongs to: {@code [datapacks/<pack>/]data/<namespace>/<folder>/...}, or null. */
    private static String registryFolder(Path file, Set<String> folders) {
        String path = file.toString().replace('\\', '/');
        int data = path.startsWith("data/") ? 0 : path.indexOf("/data/") + 1;
        String[] parts = path.substring(data).split("/", 3);
        if (parts.length < 3 || !parts[0].equals("data")) {
            return null;
        }
        return folders.stream().filter(folder -> parts[2].startsWith(folder + "/")).findFirst().orElse(null);
    }

    private static void collect(JsonObject condition, Path file, Map<String, Path> found) {
        List<JsonElement> nested = new ArrayList<>();
        if (condition.has("values")) {
            condition.getAsJsonArray("values").forEach(nested::add);
        } else if (condition.has("value") && condition.get("value").isJsonObject()) {
            nested.add(condition.get("value"));
        }
        if (nested.isEmpty()) {
            found.putIfAbsent(condition.toString(), file);
        }
        nested.forEach(child -> collect(child.getAsJsonObject(), file, found));
    }
}
