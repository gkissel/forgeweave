package dev.gkissel.forgeweave.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

import dev.gkissel.forgeweave.material.MaterialForm;
import dev.gkissel.forgeweave.material.MaterialForms;
import dev.gkissel.forgeweave.material.MaterialForms.FormedMaterial;

/**
 * docs/SCOPE.md D-M8-30 (issue #1728): every dust Forgeweave registers can be made in each supported
 * grinding machine, and no way of making one gives back more metal than it took.
 */
class DustRecipeTest {
    private static final Path ROOT = LocalizationAuditTest.projectRoot();
    private static final Path MAIN = ROOT.resolve("src/main/resources/data/forgeweave/recipe");
    private static final Path GENERATED = ROOT.resolve("src/generated/resources/data/forgeweave/recipe");

    private static final Map<String, Path> MACHINES = Map.of(
            "create", MAIN.resolve("create/crushing"),
            "immersiveengineering", MAIN.resolve("immersive_engineering/crusher"),
            "enderio", MAIN.resolve("enderio/sag_milling"),
            "mekanism", MAIN.resolve("mekanism"),
            "occultism", GENERATED.resolve("compat/occultism/crushing"));

    /** Dusts the other mod makes by itself, read out of its 1.21.1 jar, so we ship no ingot row for them. */
    private static final Map<String, Set<String>> OWN = Map.of(
            "immersiveengineering", Set.of("cobalt", "ardite", "manyullyn", "rose_gold", "steel"),
            "mekanism", Set.of("steel"),
            "occultism", Set.of("cobalt", "steel"));

    private static final Pattern INPUT = Pattern.compile(
            "c:(ores|raw_materials|storage_blocks/raw|gems|ingots|dirty_dusts)[/_](.+)");

    /** The most dusts one of each input may give. A Standard Core gives 1.5 ingots for a raw ore. */
    private static final Map<String, Double> LIMITS = Map.of(
            "ores", 2.0, "raw_materials", 4 / 3.0, "storage_blocks/raw", 12.0, "gems", 1.0, "ingots", 1.0,
            "dirty_dusts", 1.0);

    /** One row: what goes in, whose dust comes out, and how many of it for one input on average. */
    private record Row(Path file, JsonObject json, String kind, String material, double yield) {}

    @Test
    void everyDustHasARecipeInEveryMachine() throws IOException {
        List<String> missing = new ArrayList<>();
        for (String mod : MACHINES.keySet()) {
            Set<String> made = new HashSet<>(OWN.getOrDefault(mod, Set.of()));
            rows(mod).forEach(row -> made.add(row.kind + "/" + row.material));
            for (FormedMaterial material : MaterialForms.ALL) {
                // An ore block needs Silk Touch, so it does not count: there must be a row for what a player holds.
                String held = material.id().equals("brimspar") ? "gems/" : "ingots/";
                if (material.forms().contains(MaterialForm.DUST) && !made.contains(material.id())
                        && !made.contains(held + material.id())) {
                    missing.add(material.id() + " dust in " + mod);
                }
            }
        }
        assertEquals(List.of(), missing, "add the material to scripts/generate_compat_processing.py "
                + "and check ForgeweaveOccultismRecipeProvider");
    }

    @Test
    void grindingNeverMakesMetalOutOfNothing() throws IOException {
        int checked = 0;
        for (String mod : MACHINES.keySet()) {
            for (Row row : rows(mod)) {
                assertTrue(row.yield <= LIMITS.get(row.kind) + 1.0E-6, row.file + " gives " + row.yield);
                if (mod.equals("enderio")) {
                    assertEquals("none", row.json.get("bonus").getAsString(), row.file + ": a grinding ball would multiply it");
                }
                if (mod.equals("occultism") && !row.kind.equals("ores")) {
                    assertTrue(row.json.get("ignore_crushing_multiplier").getAsBoolean(), row.file + ": a spirit would multiply it");
                }
                checked++;
            }
        }
        assertTrue(checked > 340, "expected to walk every dust row, found " + checked);
    }

    /** The other half of a loop: a dust, an ingot or a plate that turned back into an ore would get the ore bonus again. */
    @Test
    void nothingTurnsRefinedMetalBackIntoOre() throws IOException {
        Pattern ore = Pattern.compile("(forgeweave:(raw_.+|.+_ore|.+_crystal)|c:(ores|raw_materials|gems|storage_blocks/raw_).+)");
        Pattern refined = Pattern.compile("(forgeweave:.+_(dust|ingot|nugget|plate|rod|gear|wire)"
                + "|c:(ingots|nuggets|dusts|small_dusts|tiny_dusts|plates|rods|gears|wires)/.+)");
        for (Path root : List.of(MAIN, GENERATED)) {
            for (Path file : json(root)) {
                List<String> made = new ArrayList<>();
                List<String> used = new ArrayList<>();
                parse(file).asMap().forEach((key, value) -> {
                    if (!key.equals("neoforge:conditions")) {
                        names(value, Set.of("result", "results", "output", "outputs").contains(key) ? made : used);
                    }
                });
                if (made.stream().anyMatch(name -> materialOf(ore, name))) {
                    assertTrue(used.stream().noneMatch(name -> refined.matcher(name).matches()),
                            file + " makes " + made + " from " + used);
                }
            }
        }
    }

    /** Only the ores with forms: slime crystals and other items that share a suffix are not metal. */
    private static boolean materialOf(Pattern ore, String name) {
        return ore.matcher(name).matches() && MaterialForms.ALL.stream().anyMatch(material -> name.contains(material.id()));
    }

    /** Every row of {@code mod} that makes a dust. */
    private static List<Row> rows(String mod) throws IOException {
        List<Row> rows = new ArrayList<>();
        for (Path file : json(MACHINES.get(mod))) {
            JsonObject json = parse(file);
            JsonElement input = Stream.of("input", "ingredient", "ingredients").filter(json::has).map(json::get).findFirst().orElse(null);
            JsonElement output = Stream.of("result", "results", "output", "outputs").filter(json::has).map(json::get).findFirst().orElseThrow();
            List<String> tags = new ArrayList<>();
            if (input != null) {
                names(input, tags);
            }
            List<String> made = new ArrayList<>();
            names(output, made);
            if (made.stream().noneMatch(name -> name.matches("forgeweave:.+(?<!_dirty)_dust|c:dusts/.+"))) {
                continue;
            }
            assertEquals(1, tags.size(), file.toString());
            assertEquals(1, made.size(), file.toString());
            Matcher matcher = INPUT.matcher(tags.getFirst());
            assertTrue(matcher.matches(), file + " grinds " + tags);
            String material = matcher.group(2);
            assertTrue(made.getFirst().equals("forgeweave:" + material + "_dust") || made.getFirst().equals("c:dusts/" + material),
                    file + " makes " + made + " from " + tags);
            double count = count(output) + (json.has("secondaries") ? count(json.get("secondaries")) : 0);
            rows.add(new Row(file, json, matcher.group(1), material, count / count(input)));
        }
        return rows;
    }

    /** How many items an input or an output stands for, chances included. */
    private static double count(JsonElement element) {
        if (element instanceof JsonArray array) {
            return array.asList().stream().mapToDouble(DustRecipeTest::count).sum();
        }
        if (!(element instanceof JsonObject object)) {
            return 1;
        }
        double chance = object.has("chance") ? object.get("chance").getAsDouble() : 1;
        for (String inner : List.of("item", "output")) {
            if (object.has(inner) && object.get(inner).isJsonObject()) {
                return chance * count(object.get(inner));
            }
        }
        return chance * (object.has("count") ? object.get("count").getAsInt() : 1);
    }

    /** Every tag and item named in {@code element}, without the {@code #} of a tag and without codec types. */
    private static void names(JsonElement element, List<String> into) {
        if (element instanceof JsonArray array) {
            array.forEach(child -> names(child, into));
        } else if (element instanceof JsonObject object) {
            object.asMap().forEach((key, value) -> {
                if (!key.endsWith("type")) {
                    names(value, into);
                }
            });
        } else if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString() && element.getAsString().contains(":")) {
            into.add(element.getAsString().replace("#", ""));
        }
    }

    private static List<Path> json(Path directory) throws IOException {
        try (Stream<Path> files = Files.walk(directory)) {
            return files.filter(path -> path.toString().endsWith(".json")).sorted().toList();
        }
    }

    private static JsonObject parse(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }
}
