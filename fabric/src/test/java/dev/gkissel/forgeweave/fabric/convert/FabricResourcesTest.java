package dev.gkissel.forgeweave.fabric.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Stream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The Fabric form of our files says what the NeoForge form says. */
class FabricResourcesTest {
    private static final List<Path> ROOTS = List.of(Path.of("../src/main/resources"), Path.of("../src/generated/resources"));
    /** How many made-up sets of mods, items and tags each file's conditions are asked about. */
    private static final int WORLDS = 32;

    @TempDir
    static Path output;

    @BeforeAll
    static void convert() throws IOException {
        FabricResources.convert(output, ROOTS);
    }

    @Test
    void everyFileLoadsInTheSameWorlds() throws IOException {
        int compared = 0;
        for (Map.Entry<String, JsonElement> file : sources().entrySet()) {
            if (!(file.getValue() instanceof JsonObject source) || !source.has("neoforge:conditions")) {
                continue;
            }
            JsonObject converted = converted(file.getKey().replace("/neoforge/biome_modifier/", "/fabric/biome_modifier/"));
            assertFalse(converted.has("neoforge:conditions"), file.getKey());
            for (int world = 0; world < WORLDS; world++) {
                Predicate<String> facts = facts(world);
                assertEquals(all(source.getAsJsonArray("neoforge:conditions"), condition -> neoForge(condition, facts)),
                        all(converted.getAsJsonArray("fabric:load_conditions"), condition -> fabric(condition, facts)),
                        file.getKey() + " in world " + world);
            }
            compared++;
        }
        assertTrue(compared > 10_000, "only " + compared + " files have conditions");
    }

    @Test
    void theRestOfAConditionalFileIsUntouched() throws IOException {
        for (Map.Entry<String, JsonElement> file : sources().entrySet()) {
            String text = file.getValue().toString();
            if (text.contains("\"neoforge:conditions\"") && !file.getKey().endsWith("pack.mcmeta")
                    && !text.matches(".*\"type\":\"neoforge:(components|difference|compound)\".*") && !file.getKey().contains("/biome_modifier/")) {
                JsonObject source = file.getValue().getAsJsonObject().deepCopy();
                JsonObject converted = converted(file.getKey());
                source.remove("neoforge:conditions");
                converted.remove("fabric:load_conditions");
                assertEquals(source, converted, file.getKey());
            }
        }
    }

    @Test
    void noFileNamesNeoForge() throws IOException {
        try (Stream<Path> files = Files.walk(output)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                assertFalse(Files.readString(file).contains("\"neoforge:"), file.toString());
                assertFalse(output.relativize(file).toString().contains("neoforge"), file.toString());
            }
        }
    }

    @Test
    void leavesOutWhatFabricDoesInCode() {
        for (String path : List.of("data/forgeweave/loot_modifiers", "data/neoforge", "datapacks", "META-INF", "wthit_plugins.json")) {
            assertFalse(Files.exists(output.resolve(path)), path);
        }
    }

    @Test
    void ingredients() {
        assertConverts("data/forgeweave/recipe/x.json", """
                {"ingredient": {"type": "neoforge:compound", "children": [{"tag": "c:ingots"},
                  {"type": "neoforge:difference", "base": {"tag": "c:gems"}, "subtracted": {"item": "minecraft:diamond"}}]}}
                """, """
                {"ingredient": {"fabric:type": "forgeweave:any", "ingredients": [{"tag": "c:ingots"},
                  {"fabric:type": "fabric:difference", "base": {"tag": "c:gems"}, "subtracted": {"item": "minecraft:diamond"}}]}}
                """);
        assertConverts("data/forgeweave/forgeweave/casting_recipe/x.json", """
                {"cast": {"type": "neoforge:components", "items": "forgeweave:arrow_head", "components": {"a:b": 1}}}
                """, """
                {"cast": {"fabric:type": "fabric:components", "base": {"item": "forgeweave:arrow_head"}, "components": {"a:b": 1}}}
                """);
        assertConverts("data/forgeweave/forgeweave/material/x.json", """
                {"repair_item": {"type": "neoforge:components", "items": "a:b", "components": {}, "strict": true}}
                """, """
                {"repair_item": {"fabric:type": "forgeweave:exact", "base": {"item": "a:b"}, "components": {}}}
                """);
    }

    @Test
    void overlays() {
        assertConverts("pack.mcmeta", """
                {"pack": {"pack_format": 48, "supported_formats": [0, 99]}, "neoforge:overlays": {"entries": [{"directory": "without_armor",
                  "formats": [0, 99], "neoforge:conditions": [
                    {"type": "neoforge:not", "value": {"type": "forgeweave:compat_toggle", "toggle": "armor"}}]}]}}
                """, """
                {"pack": {"pack_format": 48, "supported_formats": [0, 99]}, "fabric:overlays": {"entries": [{"directory": "without_armor",
                  "condition": {"condition": "fabric:not", "value": {"condition": "forgeweave:compat_toggle", "toggle": "armor"}}}]}}
                """);
    }

    @Test
    void buckets() throws IOException {
        assertEquals(JsonParser.parseString("""
                {"parent": "minecraft:item/generated", "loader": "forgeweave:masked_fluid", "fluid": "forgeweave:molten_iron",
                  "textures": {"base": "minecraft:item/bucket", "mask": "forgeweave:item/mask/bucket_fluid"}}
                """), converted("assets/forgeweave/models/item/molten_iron_bucket.json"));
    }

    /** NeoForge asks the model, the game a list of blocks. */
    @Test
    void blockLayers() throws IOException {
        JsonObject layers = converted("assets/forgeweave/fabric_block_layers.json");
        assertTrue(layers.getAsJsonArray("minecraft:translucent").toString().contains("\"forgeweave:borderless_clear_glass\""), layers.toString());
        assertEquals(JsonParser.parseString("{\"minecraft:translucent\": [\"a:two\"], \"minecraft:cutout\": [\"a:child\"]}"),
                FabricResources.layers(new TreeMap<>(Map.of(
                        "a:child", object("{'variants': {'': {'model': 'a:block/child'}}}"),
                        "a:two", object("{'multipart': [{'apply': {'model': 'a:block/child'}}, {'apply': [{'model': 'a:block/glass'}]}]}"),
                        "a:solid", object("{'variants': {'': {'model': 'a:block/solid'}}}"))),
                        Map.of("a:block/child", object("{'parent': 'a:block/base'}"),
                                "a:block/base", object("{'render_type': 'minecraft:cutout'}"),
                                "a:block/glass", object("{'render_type': 'minecraft:translucent'}"),
                                "a:block/solid", object("{'parent': 'minecraft:block/cube'}"))));
    }

    private static JsonObject object(String json) {
        return JsonParser.parseString(json.replace('\'', '"')).getAsJsonObject();
    }

    @Test
    void biomeModifiers() throws IOException {
        assertEquals(JsonParser.parseString("""
                {"type": "fabric:add_features", "biomes": "#minecraft:is_nether",
                  "features": ["forgeweave:ardite_ore", "forgeweave:ardite_ore_band"], "step": "underground_ores"}
                """), converted("data/forgeweave/fabric/biome_modifier/ardite_ore.json"));
    }

    /** {@code StorageAdapters} trades the fluids in this tag by the ingot. */
    @Test
    void ingotMetals() throws IOException {
        List<JsonElement> metals = converted("data/forgeweave/tags/fluid/ingot_metals.json").getAsJsonArray("values").asList();
        List<String> ours = metals.stream().filter(JsonElement::isJsonPrimitive).map(JsonElement::getAsString).toList();
        assertTrue(ours.containsAll(List.of("forgeweave:molten_iron", "forgeweave:molten_manyullyn")), ours.toString());
        for (String other : List.of("molten_clay", "molten_dirt", "molten_seared_stone", "molten_emerald", "molten_glass", "blood")) {
            assertFalse(ours.contains("forgeweave:" + other), other);
        }
    }

    @Test
    void stopsOnWhatItDoesNotKnow() {
        for (String json : List.of(
                "{\"neoforge:conditions\": [{\"type\": \"neoforge:never\"}]}",
                "{\"neoforge:conditions\": [{\"type\": \"neoforge:tag_empty\", \"tag\": \"c:x\", \"registry\": \"minecraft:block\"}]}",
                "{\"input\": {\"type\": \"neoforge:intersection\", \"children\": []}}",
                "{\"input\": {\"type\": \"neoforge:components\", \"items\": \"a:b\", \"components\": {}, \"count\": 2}}",
                "{\"values\": [\"#neoforge:is_magic\"]}",
                "{\"nested\": {\"neoforge:conditions\": []}}")) {
            assertThrows(RuntimeException.class,
                    () -> FabricResources.contents("data/forgeweave/recipe/x.json", JsonParser.parseString(json)), json);
        }
        assertThrows(RuntimeException.class, () -> FabricResources.path("data/neoforge/data_maps/item/furnace_fuels.json"));
    }

    private static void assertConverts(String path, String neoForge, String fabric) {
        assertEquals(JsonParser.parseString(fabric), FabricResources.contents(path, JsonParser.parseString(neoForge)));
    }

    private static JsonObject converted(String path) throws IOException {
        return JsonParser.parseString(Files.readString(output.resolve(path))).getAsJsonObject();
    }

    /** Our files by path, without the ones the Fabric jar leaves out. */
    private static Map<String, JsonElement> sources() throws IOException {
        Map<String, JsonElement> sources = new TreeMap<>();
        for (Path root : ROOTS) {
            try (Stream<Path> files = Files.walk(root)) {
                for (Path file : files.filter(file -> file.toString().matches(".*\\.(json|mcmeta)")).toList()) {
                    String path = root.relativize(file).toString().replace('\\', '/');
                    if (!path.matches("(datapacks|META-INF|data/neoforge|data/forgeweave/loot_modifiers)/.*")) {
                        sources.putIfAbsent(path, JsonParser.parseString(Files.readString(file)));
                    }
                }
            }
        }
        return sources;
    }

    /** Makes up whether a mod, an item or a tag is there, the same way each time for one world. */
    private static Predicate<String> facts(int world) {
        return fact -> (((fact + '/' + world).hashCode() * 0x9E3779B9) >>> 31) == 0;
    }

    private static boolean all(JsonArray conditions, Predicate<JsonObject> test) {
        return conditions.asList().stream().map(JsonElement::getAsJsonObject).allMatch(test);
    }

    /** Reads a condition as NeoForge's documentation describes it. */
    private static boolean neoForge(JsonObject condition, Predicate<String> facts) {
        String type = condition.get("type").getAsString();
        return switch (type) {
            case "neoforge:or" -> condition.getAsJsonArray("values").asList().stream()
                    .anyMatch(value -> neoForge(value.getAsJsonObject(), facts));
            case "neoforge:not" -> !neoForge(condition.getAsJsonObject("value"), facts);
            case "neoforge:mod_loaded" -> facts.test("mod " + condition.get("modid").getAsString());
            case "neoforge:and" -> condition.getAsJsonArray("values").asList().stream()
                    .allMatch(value -> neoForge(value.getAsJsonObject(), facts));
            case "neoforge:item_exists" -> facts.test("item " + condition.get("item").getAsString());
            case "neoforge:tag_empty" -> !facts.test("tag " + condition.get("tag").getAsString());
            default -> ours(type, condition, facts);
        };
    }

    /** Reads a condition as Fabric API and {@code ForgeweaveFabricConditions} do. */
    private static boolean fabric(JsonObject condition, Predicate<String> facts) {
        String type = condition.get("condition").getAsString();
        return switch (type) {
            case "fabric:or" -> condition.getAsJsonArray("values").asList().stream()
                    .anyMatch(value -> fabric(value.getAsJsonObject(), facts));
            case "fabric:not" -> !fabric(condition.getAsJsonObject("value"), facts);
            case "fabric:all_mods_loaded" -> condition.getAsJsonArray("values").asList().stream()
                    .allMatch(mod -> facts.test("mod " + mod.getAsString()));
            case "fabric:and" -> condition.getAsJsonArray("values").asList().stream()
                    .allMatch(value -> fabric(value.getAsJsonObject(), facts));
            case "forgeweave:item_exists" -> facts.test("item " + condition.get("item").getAsString());
            case "forgeweave:tag_empty" -> !facts.test("tag " + condition.get("tag").getAsString());
            default -> ours(type, condition, facts);
        };
    }

    /** The conditions that have one id and one set of fields on both loaders. */
    private static boolean ours(String type, JsonObject condition, Predicate<String> facts) {
        return switch (type) {
            case "forgeweave:common_tag_filled" -> condition.getAsJsonArray("tags").asList().stream()
                    .anyMatch(tag -> facts.test("mod tag " + tag.getAsString()));
            case "forgeweave:compat_toggle" -> facts.test("toggle " + condition.get("toggle").getAsString());
            default -> throw new AssertionError("unknown condition " + condition);
        };
    }
}
