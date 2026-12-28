package dev.gkissel.forgeweave.fabric.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

/**
 * Both loaders must load the same files from the same conditions. The two readers below are written from
 * each loader's own condition classes and share nothing with {@link FabricResources}, so a mistake in the
 * converter does not cancel itself out.
 */
class FabricResourcesTest {
    private static final List<Path> ROOTS = List.of(
            Path.of("../src/main/resources"), Path.of("../src/generated/resources"));

    /** Every resource with conditions, by path, as the NeoForge jar has it. */
    private static Map<String, JsonObject> conditional() {
        Map<String, JsonObject> found = new TreeMap<>();
        for (Path root : ROOTS) {
            try (Stream<Path> files = Files.walk(root)) {
                files.filter(file -> file.toString().endsWith(".json")).forEach(file -> {
                    String path = root.relativize(file).toString().replace('\\', '/');
                    if (path.startsWith("assets/") || path.startsWith("resourcepacks/")) {
                        return;
                    }
                    JsonElement json = JsonParser.parseString(read(file));
                    if (json instanceof JsonObject object && object.has("neoforge:conditions")) {
                        found.put(path, object);
                    }
                });
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
        return found;
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    @Test
    void bothLoadersDecideEveryFileTheSame() {
        Map<String, JsonObject> files = conditional();
        assertTrue(files.size() > 10_000, "only " + files.size() + " conditional files found");
        Random random = new Random(1492);
        List<String> differ = new ArrayList<>();
        files.forEach((path, neoForge) -> {
            if (FabricResources.path(path).isEmpty()) {
                return;
            }
            JsonObject fabric = FabricResources.convert(path, neoForge).getAsJsonObject();
            assertFalse(fabric.has("neoforge:conditions"), path);
            Set<String> facts = new TreeSet<>();
            neoForge.getAsJsonArray("neoforge:conditions").forEach(condition -> neoForgeTest(condition, facts, Set.of()));
            for (Set<String> world : worlds(List.copyOf(facts), random)) {
                boolean onNeoForge = neoForge.getAsJsonArray("neoforge:conditions").asList().stream()
                        .allMatch(condition -> neoForgeTest(condition, new HashSet<>(), world));
                boolean onFabric = fabric.getAsJsonArray("fabric:load_conditions").asList().stream()
                        .allMatch(condition -> fabricTest(condition, world));
                if (onNeoForge != onFabric) {
                    differ.add(path + " with " + world);
                    break;
                }
            }
        });
        assertEquals(List.of(), differ);
    }

    /** Every set of true facts for up to six of them, else 128 random sets. */
    private static List<Set<String>> worlds(List<String> facts, Random random) {
        int all = 1 << Math.min(facts.size(), 7);
        List<Set<String>> worlds = new ArrayList<>();
        for (int i = 0; i < all; i++) {
            Set<String> world = new HashSet<>();
            for (int fact = 0; fact < facts.size(); fact++) {
                if (facts.size() <= 6 ? (i >> fact & 1) == 1 : random.nextBoolean()) {
                    world.add(facts.get(fact));
                }
            }
            worlds.add(world);
        }
        return worlds;
    }

    /** NeoForge's reading: the kind is in {@code type}. Collects every fact it asks about into {@code asked}. */
    private static boolean neoForgeTest(JsonElement element, Set<String> asked, Set<String> world) {
        JsonObject condition = element.getAsJsonObject();
        String type = condition.get("type").getAsString();
        return switch (type) {
            case "neoforge:or" -> {
                boolean any = false;
                for (JsonElement value : condition.getAsJsonArray("values")) {
                    any |= neoForgeTest(value, asked, world);
                }
                yield any;
            }
            case "neoforge:not" -> !neoForgeTest(condition.get("value"), asked, world);
            case "neoforge:mod_loaded" -> fact("mod " + condition.get("modid").getAsString(), asked, world);
            case "neoforge:registered" -> {
                assertFalse(condition.has("registry"), "this test only knows items");
                yield fact("item " + condition.get("value").getAsString(), asked, world);
            }
            case "neoforge:tag_empty" -> !fact("tag " + condition.get("tag").getAsString(), asked, world);
            case "forgeweave:item_registered" -> fact("item " + condition.get("value").getAsString(), asked, world);
            case "forgeweave:compat_toggle" -> fact("toggle " + condition.get("toggle").getAsString(), asked, world);
            case "forgeweave:common_tag_filled" -> {
                boolean any = false;
                for (JsonElement tag : condition.getAsJsonArray("tags")) {
                    any |= fact("mod tag " + tag.getAsString(), asked, world);
                }
                yield any;
            }
            default -> throw new AssertionError("no reading for " + type);
        };
    }

    /** Fabric's reading: the kind is in {@code condition}, and the built-in checks take {@code values}. */
    private static boolean fabricTest(JsonElement element, Set<String> world) {
        JsonObject condition = element.getAsJsonObject();
        String type = condition.get("condition").getAsString();
        return switch (type) {
            case "fabric:or" -> condition.getAsJsonArray("values").asList().stream()
                    .anyMatch(value -> fabricTest(value, world));
            case "fabric:not" -> !fabricTest(condition.get("value"), world);
            case "fabric:all_mods_loaded" -> condition.getAsJsonArray("values").asList().stream()
                    .allMatch(mod -> world.contains("mod " + mod.getAsString()));
            case "fabric:registry_contains" -> condition.getAsJsonArray("values").asList().stream()
                    .allMatch(item -> world.contains("item " + item.getAsString()));
            case "forgeweave:tag_empty" -> !world.contains("tag " + condition.get("tag").getAsString());
            case "forgeweave:item_registered" -> world.contains("item " + condition.get("value").getAsString());
            case "forgeweave:compat_toggle" -> world.contains("toggle " + condition.get("toggle").getAsString());
            case "forgeweave:common_tag_filled" -> condition.getAsJsonArray("tags").asList().stream()
                    .anyMatch(tag -> world.contains("mod tag " + tag.getAsString()));
            default -> throw new AssertionError("no reading for " + type);
        };
    }

    private static boolean fact(String fact, Set<String> asked, Set<String> world) {
        asked.add(fact);
        return world.contains(fact);
    }

    @Test
    void ingredientsTakeFabricsNames() {
        assertConverts("""
                {"neoforge:ingredient_type": "neoforge:compound", "children": ["#c:ingots", "minecraft:brick"]}""", """
                {"fabric:type": "forgeweave:any", "ingredients": ["#c:ingots", "minecraft:brick"]}""");
        assertConverts("""
                {"neoforge:ingredient_type": "neoforge:difference", "base": "#c:gems", "subtracted": "minecraft:emerald"}""", """
                {"fabric:type": "fabric:difference", "base": "#c:gems", "subtracted": "minecraft:emerald"}""");
        assertConverts("""
                {"neoforge:ingredient_type": "neoforge:components", "items": "minecraft:stick", "components": {"minecraft:damage": 1}}""", """
                {"fabric:type": "fabric:components", "base": "minecraft:stick", "components": {"minecraft:damage": 1}}""");
    }

    @Test
    void aBlockStateNamesItsModelTypeForFabric() {
        assertEquals(JsonParser.parseString("""
                {"variants": {"": {"model": "forgeweave:block/pane", "fabric:type": "forgeweave:connected_pane"}}}"""),
                FabricResources.convert("assets/forgeweave/blockstates/pane.json", JsonParser.parseString("""
                {"variants": {"": {"type": "forgeweave:connected_pane", "model": "forgeweave:block/pane"}}}""")));
    }

    @Test
    void aBucketIsVanillasWithTheFluidOverIt() {
        assertConverts("""
                {"model": {"type": "neoforge:fluid_container", "fluid": "forgeweave:iron",
                 "textures": {"base": "minecraft:item/bucket", "fluid": "neoforge:item/mask/bucket_fluid"}}}""", """
                {"model": {"type": "minecraft:composite", "models": [
                 {"type": "minecraft:model", "model": "minecraft:item/bucket"},
                 {"type": "forgeweave:masked_fluid", "fluid": "forgeweave:iron", "mask": "forgeweave:item/mask/bucket_fluid"}]}}""");
    }

    @Test
    void anythingWithoutAFabricFormFails() {
        assertThrows(IllegalArgumentException.class, () -> convert("""
                {"neoforge:conditions": [{"type": "neoforge:brand_new"}]}"""));
        assertThrows(IllegalArgumentException.class, () -> convert("""
                {"a": {"neoforge:ingredient_type": "neoforge:brand_new"}}"""));
        assertThrows(IllegalStateException.class, () -> convert("""
                {"type": "neoforge:brand_new"}"""));
    }

    @Test
    void neoForgeOnlyFilesStayOut() {
        assertEquals(Optional.empty(), FabricResources.path("data/neoforge/data_maps/fluid/fluid_temperatures.json"));
        assertEquals(Optional.empty(), FabricResources.path("data/forgeweave/loot_modifiers/wither_skeleton.json"));
        assertEquals(Optional.of("data/forgeweave/fabric/biome_modifier/cobalt_ore.json"),
                FabricResources.path("data/forgeweave/neoforge/biome_modifier/cobalt_ore.json"));
    }

    private static JsonElement convert(String json) {
        return FabricResources.convert("data/forgeweave/recipe/test.json", JsonParser.parseString(json));
    }

    private static void assertConverts(String neoForge, String fabric) {
        assertEquals(JsonParser.parseString(fabric), convert(neoForge));
    }

    @Test
    void ingotMetalsAreWhatCastsIntoIngots() throws IOException {
        String metals = FabricResources.ingotMetals(ROOTS.getFirst()).toString();
        assertTrue(metals.contains("\"forgeweave:molten_iron\""), metals);
        assertTrue(metals.contains("\"#c:molten_steel\""), metals);
        assertFalse(metals.contains("molten_clay\"") || metals.contains("molten_glass\""), metals);
    }
}
