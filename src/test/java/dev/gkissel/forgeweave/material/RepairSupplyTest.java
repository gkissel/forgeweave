package dev.gkissel.forgeweave.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

/**
 * Whatever opens a material's gate must also bring something that repairs its gear. The Tool Station takes
 * every {@code crafting_items} entry and the {@code repair_item}, also for a {@code cast_only} metal ({@code
 * CraftingItemRepairGameTests}), so {@code repair_item} may name one mod's item while another mod's comes in
 * through a crafting item.
 *
 * <p>No partner mod is on the test classpath, so this cannot look inside a tag: a material that repairs with
 * any tag passes for a gate that names an item.
 */
class RepairSupplyTest {
    private static final String DATA = "src/main/resources/data/forgeweave/forgeweave/";

    @Test
    void everythingThatOpensAMaterialAlsoRepairsIt() throws IOException {
        List<String> stuck = new ArrayList<>();
        int gated = 0;
        try (Stream<Path> files = Files.list(data("material"))) {
            for (Path file : files.sorted().toList()) {
                String id = file.getFileName().toString().replace(".json", "");
                JsonObject material = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                Set<String> openers = new HashSet<>();
                openers(material.get("neoforge:conditions"), openers);
                gated += openers.isEmpty() ? 0 : 1;
                stuck.addAll(stuck(id, material, openers));
            }
        }
        assertTrue(gated > 100, "only " + gated + " gated materials found");
        assertEquals(List.of(), stuck);
    }

    /** One of two providers with no way to repair: the test above has to see it. */
    @Test
    void aProviderWithoutARepairItemIsFound() {
        JsonObject material = JsonParser.parseString("""
                {"crafting_items": [{"ingredient": {"item": "a:ingot"}, "value": 144}], "repair_item": {"item": "a:ingot"}}
                """).getAsJsonObject();
        assertEquals(List.of("test: b:ingot"), stuck("test", material, Set.of("a:ingot", "b:ingot")));
    }

    private static List<String> stuck(String id, JsonObject material, Set<String> openers) {
        Set<String> repairs = new HashSet<>();
        material.getAsJsonArray("crafting_items").forEach(item -> names(item.getAsJsonObject().get("ingredient"), repairs));
        names(material.get("repair_item"), repairs);
        // Our own alloys open on an ingredient and repair with the alloy, and a metal that only comes raw can
        // still be poured into a shard, which repairs.
        boolean ownItem = repairs.stream().anyMatch(name -> name.startsWith("forgeweave:"));
        boolean shard = Files.exists(data("casting_recipe/shard_" + id + ".json"));
        boolean anyTag = repairs.stream().anyMatch(name -> name.startsWith("#"));
        return openers.stream().filter(opener -> !repairs.contains(opener) && !ownItem)
                .filter(opener -> opener.startsWith("#") ? !shard : !anyTag)
                .sorted().map(opener -> id + ": " + opener).toList();
    }

    /** The items, and the tags with a # in front, that can open the gate. A mod id alone names neither. */
    private static void openers(JsonElement json, Set<String> found) {
        if (json == null) {
            return;
        }
        if (json.isJsonArray()) {
            json.getAsJsonArray().forEach(entry -> openers(entry, found));
            return;
        }
        JsonObject condition = json.getAsJsonObject();
        if (condition.get("type").getAsString().equals("neoforge:item_exists")) {
            found.add(condition.get("item").getAsString());
        }
        if (condition.has("tags")) {
            condition.getAsJsonArray("tags").forEach(tag -> found.add("#" + tag.getAsString()));
        }
        openers(condition.get("values"), found);
    }

    private static void names(JsonElement ingredient, Set<String> found) {
        if (ingredient.isJsonArray()) {
            ingredient.getAsJsonArray().forEach(entry -> names(entry, found));
            return;
        }
        JsonObject json = ingredient.getAsJsonObject();
        if (json.has("tag")) {
            found.add("#" + json.get("tag").getAsString());
        }
        for (String key : List.of("item", "items")) {
            if (json.has(key) && json.get(key).isJsonPrimitive()) {
                found.add(json.get(key).getAsString());
            }
        }
    }

    /** The test JVM's working directory differs per runner, so walk up to the repository root. */
    private static Path data(String path) {
        Path root = Path.of("").toAbsolutePath();
        while (root != null && !Files.isDirectory(root.resolve(DATA))) {
            root = root.getParent();
        }
        if (root == null) {
            throw new IllegalStateException("no " + DATA + " above " + Path.of("").toAbsolutePath());
        }
        return root.resolve(DATA + path);
    }
}
