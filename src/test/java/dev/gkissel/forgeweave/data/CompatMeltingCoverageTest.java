package dev.gkissel.forgeweave.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

class CompatMeltingCoverageTest {
    private static final Path DATA = LocalizationAuditTest.projectRoot()
            .resolve("src/main/resources/data/forgeweave/forgeweave");

    @Test
    void castingNeverNamesAnAbsentProviderOutput() throws IOException {
        try (var files = Files.list(DATA.resolve("casting_recipe"))) {
            for (Path path : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                JsonObject recipe = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                if (recipe.getAsJsonObject("result").has("common_tag")) {
                    continue; // Guarded by sharedMetalsCastWhateverIngotAnInstalledModTags below.
                }
                String output = recipe.getAsJsonObject("result").get("id").getAsString();
                if (output.startsWith("forgeweave:") || output.startsWith("minecraft:")) {
                    continue;
                }
                assertTrue(recipe.has("neoforge:conditions"), path.toString());
                boolean guarded = false;
                for (var condition : recipe.getAsJsonArray("neoforge:conditions")) {
                    var object = condition.getAsJsonObject();
                    guarded |= object.get("type").getAsString().equals("forgeweave:item_registered")
                            && object.has("value") && object.get("value").getAsString().equals(output);
                }
                assertTrue(guarded, path + " must require its own output item " + output);
            }
        }
    }

    @Test
    void everyMekanismOreChainMeltsWithoutMultiplyingProcessedMetal() throws IOException {
        for (String metal : List.of("iron", "gold", "copper", "osmium", "tin", "lead", "uranium")) {
            for (String family : List.of("ores", "raw_materials", "storage_blocks/raw_",
                    "dusts", "dirty_dusts", "clumps", "shards", "crystals")) {
                String tag = "c:" + (family.endsWith("_") ? family + metal : family + "/" + metal);
                JsonObject recipe = findMeltingTag(tag);
                boolean ore = family.equals("ores") || family.equals("raw_materials") || family.endsWith("_");
                assertEquals(ore, recipe.has("ore") && recipe.get("ore").getAsBoolean(), tag);
                assertEquals(family.endsWith("_") ? 1296 : 144, recipe.get("amount").getAsInt(), tag);
                assertEquals("forgeweave:molten_" + metal, recipe.get("fluid").getAsString(), tag);
            }
        }
    }

    /**
     * Mekanism 10.8 took its clumps, shards, crystals and dirty dusts out of the common tags and into its
     * own. One row takes both, so a recipe viewer lists the form once, whoever makes it.
     */
    @Test
    void oreChainRowsTakeMekanismsOwnTagNextToTheCommonOne() throws IOException {
        int rows = 0;
        try (var files = Files.list(DATA.resolve("melting_recipe"))) {
            for (Path path : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                JsonObject recipe = read("melting_recipe/" + path.getFileName());
                List<String> common = inputs(recipe).stream()
                        .filter(input -> input.matches("#c:(clumps|shards|crystals|dirty_dusts)/.*")).toList();
                if (common.isEmpty()) {
                    continue;
                }
                List<String> both = new ArrayList<>(common);
                common.forEach(input -> both.add(input.replace("#c:", "#mekanism:")));
                assertEquals(both, inputs(recipe), path.toString());
                assertEquals(144, recipe.get("amount").getAsInt(), path.toString());
                assertFalse(recipe.has("ore") || recipe.has("processed_ore"), path + " must give 144 mB in every core");
                rows++;
            }
        }
        assertEquals(4 * 16, rows, "four forms of sixteen metals");
    }

    @Test
    void refinedMekanismMetalsStayAtOneToOneYield() throws IOException {
        for (String metal : List.of("bronze", "steel", "refined_obsidian", "refined_glowstone")) {
            for (String family : List.of("ingots", "nuggets", "storage_blocks")) {
                JsonObject recipe = findMeltingTag("c:" + family + "/" + metal);
                assertFalse(recipe.has("ore") && recipe.get("ore").getAsBoolean(), metal);
            }
        }
    }

    @Test
    void craftingAlloysKeepMekanismsCraftingProgression() throws IOException {
        for (var entry : Map.of("infused_alloy", "alloy_infused", "reinforced_alloy", "alloy_reinforced",
                "atomic_alloy", "alloy_atomic").entrySet()) {
            JsonObject material = read("material/" + entry.getKey() + ".json");
            assertFalse(material.has("cast_only") && material.get("cast_only").getAsBoolean());
            assertEquals("mekanism:" + entry.getValue(), material.get("repair_item").getAsString());
            assertEquals("mekanism:" + entry.getValue(), material.getAsJsonArray("neoforge:conditions")
                    .get(0).getAsJsonObject().get("value").getAsString());
            assertTrue(material.getAsJsonObject("traits").has("armor"));
        }
    }

    @Test
    void neoVitaeUsesRealItemsAndOnlyMultipliesRawDemonite() throws IOException {
        for (String form : List.of("ore", "ingot", "block", "raw", "raw_block", "dust", "fragment", "gravel")) {
            JsonObject recipe = read("melting_recipe/hellforged_" + form + ".json");
            if (!form.equals("ore")) {
                assertTrue(recipe.get("input").getAsString().startsWith("neovitae:"));
            }
            assertEquals(form.equals("ore") || form.startsWith("raw"), recipe.has("ore") && recipe.get("ore").getAsBoolean());
            assertEquals(1600, recipe.get("temperature").getAsInt());
        }
        JsonObject trait = read("trait_definition/vitae_siphon.json");
        assertEquals("forgeweave:lifesteal", trait.get("behavior").getAsString());
        assertEquals(0.1, trait.get("fraction").getAsDouble());
        assertEquals(2.0, trait.get("cap").getAsDouble());
    }

    /**
     * A gated alloy's dusts load only when its ingot row does. Release testing (PR #1140) found
     * {@code atomic_matter_alloy_dust.json} with no Mekanism condition; the dust generator had left
     * it off every compat alloy's three dusts.
     */
    @Test
    void aGatedMaterialsDustsCarryItsIngotRowsCondition() throws IOException {
        int gated = 0;
        try (var files = Files.list(DATA.resolve("melting_recipe"))) {
            for (Path ingot : files.filter(p -> p.getFileName().toString().endsWith("_ingot.json")).sorted().toList()) {
                JsonObject ingotRow = JsonParser.parseString(Files.readString(ingot)).getAsJsonObject();
                if (!ingotRow.has("neoforge:conditions")) {
                    continue;
                }
                String id = ingot.getFileName().toString().replace("_ingot.json", "");
                for (String form : List.of("dust", "tiny_dust")) {
                    Path dust = DATA.resolve("melting_recipe/" + id + "_" + form + ".json");
                    if (!Files.exists(dust)) {
                        continue;
                    }
                    gated++;
                    JsonObject dustRow = read("melting_recipe/" + id + "_" + form + ".json");
                    assertTrue(dustRow.has("neoforge:conditions"), dust.getFileName() + " has no condition");
                    // A dust may ask for more (neovitae's names its own dust item), never less.
                    for (var condition : ingotRow.getAsJsonArray("neoforge:conditions")) {
                        assertTrue(dustRow.getAsJsonArray("neoforge:conditions").contains(condition),
                                dust.getFileName() + " is missing " + condition);
                    }
                }
            }
        }
        assertTrue(gated > 0, "expected gated dust rows, atomic matter alloy's among them");
    }

    /**
     * Issue #1150: a material's nugget, block and dust rows name the same common tag its ingot row
     * melts. The gap fill once keyed Elementarium's dusts on the material id
     * ({@code c:dusts/elementarium_chromium}), a tag no item fills, while the ingot row and the mod
     * itself use {@code c:ingots/chromium}.
     */
    @Test
    void everyFormRowNamesItsIngotRowsCommonTag() throws IOException {
        Map<String, String> folders = Map.of("nugget", "nuggets", "block", "storage_blocks",
                "dust", "dusts", "tiny_dust", "tiny_dusts");
        int checked = 0;
        try (var files = Files.list(DATA.resolve("melting_recipe"))) {
            for (Path ingot : files.filter(p -> p.getFileName().toString().endsWith("_ingot.json")).sorted().toList()) {
                var input = JsonParser.parseString(Files.readString(ingot)).getAsJsonObject().get("input");
                if (!input.isJsonPrimitive() || !input.getAsString().startsWith("#c:ingots/")) {
                    continue;
                }
                String common = input.getAsString().substring("#c:ingots/".length());
                String id = ingot.getFileName().toString().replace("_ingot.json", "");
                for (var form : folders.entrySet()) {
                    Path row = DATA.resolve("melting_recipe/" + id + "_" + form.getKey() + ".json");
                    if (!Files.exists(row)) {
                        continue;
                    }
                    var formInput = read("melting_recipe/" + row.getFileName()).get("input");
                    // 26.3 writes an ingredient as a string, "#c:..." for a tag.
                    var tags = (formInput.isJsonArray() ? formInput.getAsJsonArray().asList() : List.of(formInput))
                            .stream()
                            .filter(t -> t.isJsonPrimitive() && t.getAsString().startsWith("#"))
                            .map(t -> t.getAsString().substring(1))
                            .toList();
                    if (tags.isEmpty()) {
                        continue;
                    }
                    String expected = "c:" + form.getValue() + "/" + common;
                    assertTrue(tags.contains(expected), row.getFileName() + " should melt " + expected);
                    checked++;
                }
            }
        }
        assertTrue(checked > 0, "expected tag-based form rows, Elementarium's dusts among them");
    }

    /**
     * Issue #1335: a row that pours or drains another mod's fluid uses that mod's own 90 mB ingot and asks
     * for the fluid's bucket. At our 144 an ingot, a trip through the smeltery would turn 5 ingots into 8.
     */
    @Test
    void anotherModsFluidKeepsItsOwnIngotPrice() throws IOException {
        Map<String, Integer> perForm = Map.of("ingot", 90, "nugget", 10, "block", 810, "plate", 90, "gear", 360);
        int melting = 0;
        int casting = 0;
        for (String folder : List.of("melting_recipe", "casting_recipe")) {
            try (var files = Files.list(DATA.resolve(folder))) {
                for (Path path : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                    JsonObject row = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                    String fluid = row.has("fluid") ? row.get("fluid").getAsString() : "forgeweave:any";
                    if (fluid.startsWith("forgeweave:") || fluid.startsWith("minecraft:")) {
                        continue;
                    }
                    JsonObject bucket = new JsonObject();
                    bucket.addProperty("type", "forgeweave:item_registered");
                    bucket.addProperty("value", fluid + "_bucket");
                    assertTrue(row.getAsJsonArray("neoforge:conditions").contains(bucket), path + " must ask for the bucket");
                    String name = path.getFileName().toString().replaceFirst("^clay_", "");
                    String form = folder.equals("melting_recipe") ? "ingot" : name.substring(0, name.indexOf('_'));
                    assertEquals(perForm.get(form), row.get("amount").getAsInt(), path.toString());
                    if (folder.equals("melting_recipe")) melting++; else casting++;
                }
            }
        }
        assertEquals(3, melting, "nethersteel, obdurium and lithium");
        assertEquals(27, casting, "nine casts for each of them");
    }

    /**
     * Issue #1250: a metal whose gate opens on a common tag alone must also cast back to an ingot then.
     * The common row needs its own tag filled, and stays off while a listed provider's row exists.
     */
    @Test
    void sharedMetalsCastWhateverIngotAnInstalledModTags() throws IOException {
        int shared = 0;
        try (var files = Files.list(DATA.resolve("material"))) {
            for (Path path : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                String id = path.getFileName().toString().replace(".json", "");
                JsonArray conditions = read("material/" + id + ".json").getAsJsonArray("neoforge:conditions");
                if (conditions == null || !conditions.toString().contains("forgeweave:common_tag_filled")) {
                    continue;
                }
                shared++;
                List<JsonElement> branches = conditions.get(0).getAsJsonObject().getAsJsonArray("values").asList();
                JsonObject common = branches.getLast().getAsJsonObject();
                assertEquals("forgeweave:common_tag_filled", common.get("type").getAsString(), id);
                JsonArray expected = new JsonArray();
                // Uranium's gate also opens on raw ore alone; pouring an ingot still needs an ingot.
                JsonObject ingotOnly = common.deepCopy();
                ingotOnly.getAsJsonArray("tags").asList().removeIf(tag -> !tag.getAsString().startsWith("c:ingots/"));
                expected.add(ingotOnly);
                for (JsonElement provider : branches.subList(0, branches.size() - 1)) {
                    JsonObject not = new JsonObject();
                    not.addProperty("type", "neoforge:not");
                    not.add("value", provider);
                    expected.add(not);
                }
                for (String row : List.of("ingot_", "clay_ingot_")) {
                    JsonObject recipe = read("casting_recipe/" + row + id + "_common.json");
                    JsonArray ingots = new JsonArray();
                    common.getAsJsonArray("tags").asList().stream()
                            .filter(tag -> tag.getAsString().startsWith("c:ingots/")).forEach(ingots::add);
                    assertEquals(ingots, recipe.getAsJsonObject("result").get("common_tag"), row + id);
                    assertEquals(Set.copyOf(expected.asList()),
                            Set.copyOf(recipe.getAsJsonArray("neoforge:conditions").asList()), row + id);
                    assertEquals("forgeweave:molten_" + id, recipe.get("fluid").getAsString());
                    assertEquals(144, recipe.get("amount").getAsInt());
                }
            }
        }
        assertEquals(19, shared, "shared metals");
    }

    /**
     * A nugget or block row named by tag needs that tag filled and the metal's own gate open, costs what
     * the item melts back into, and never shares a pour with a hand-written Mekanism row.
     */
    @Test
    void commonNuggetsAndBlocksPourAtTheirMeltingPrice() throws IOException {
        int rows = 0;
        for (var form : Map.of("nugget_", 16, "clay_nugget_", 16, "block_", 1296).entrySet()) {
            try (var files = Files.list(DATA.resolve("casting_recipe"))) {
                for (Path path : files.filter(p -> p.getFileName().toString().startsWith(form.getKey())
                        && p.toString().endsWith("_common.json")).toList()) {
                    String name = path.getFileName().toString();
                    String metal = name.substring(form.getKey().length(), name.length() - "_common.json".length());
                    JsonObject row = read("casting_recipe/" + name);
                    if (!row.get("fluid").getAsString().startsWith("forgeweave:")) {
                        continue; // Priced by anotherModsFluidKeepsItsOwnIngotPrice above.
                    }
                    assertEquals(form.getValue(), row.get("amount").getAsInt(), name);
                    assertEquals("forgeweave:molten_" + metal, row.get("fluid").getAsString(), name);
                    List<JsonElement> conditions = row.getAsJsonArray("neoforge:conditions").asList();
                    assertTrue(conditions.stream().map(JsonElement::getAsJsonObject)
                            .anyMatch(condition -> condition.get("type").getAsString().equals("forgeweave:common_tag_filled")
                                    && condition.get("tags").equals(row.getAsJsonObject("result").get("common_tag"))), name);
                    Path ingot = DATA.resolve("melting_recipe/" + metal + "_ingot.json");
                    JsonObject melting = read("melting_recipe/" + (Files.exists(ingot) ? metal + "_ingot" : metal) + ".json");
                    if (melting.has("neoforge:conditions")) {
                        assertTrue(conditions.containsAll(melting.getAsJsonArray("neoforge:conditions").asList()), name);
                    }
                    if (Files.exists(DATA.resolve("casting_recipe/" + form.getKey() + metal + "_mekanism.json"))) {
                        assertTrue(conditions.toString().contains("neoforge:not"), name);
                    }
                    rows++;
                }
            }
        }
        assertEquals(260, rows); // 273 on 1.21.1, less Botania's three metals and Thaumaturge's two, which have no 26.3 build
        assertFalse(Files.exists(DATA.resolve("casting_recipe/block_ludicrite_common.json")),
                "a ludicrite block holds an end crystal");
        assertEquals(8 * 144, read("melting_recipe/ludicrite_block.json").get("amount").getAsInt());
    }

    /**
     * Issue #1277: a metal with no tool material opens on its ingot tag alone and casts back at the price
     * it melts at. Its ingot row is its only melting row, because MeltingForms prices the rest from it.
     */
    @Test
    void metalsWithoutAMaterialMeltAndCastByTagAlone() throws IOException {
        for (String metal : List.of("lumium", "signalum", "enderium", "cast_iron", "stainless_steel", "plutonium", "antimony",
                "thorium")) {
            assertFalse(Files.exists(DATA.resolve("material/" + metal + ".json")), metal);
            JsonObject melting = read("melting_recipe/" + metal + "_ingot.json");
            assertEquals("#c:ingots/" + metal, melting.get("input").getAsString());
            assertEquals("forgeweave:molten_" + metal, melting.get("fluid").getAsString());
            assertEquals(144, melting.get("amount").getAsInt(), metal);
            JsonArray gate = melting.getAsJsonArray("neoforge:conditions");
            assertEquals("[{\"type\":\"forgeweave:common_tag_filled\",\"tags\":[\"c:ingots/" + metal + "\"]}]", gate.toString());
            for (String row : List.of("ingot_", "clay_ingot_")) {
                JsonObject casting = read("casting_recipe/" + row + metal + "_common.json");
                assertEquals(melting.get("fluid"), casting.get("fluid"), row + metal);
                assertEquals(144, casting.get("amount").getAsInt(), row + metal);
                assertEquals(gate, casting.getAsJsonArray("neoforge:conditions"), row + metal);
                assertEquals("[\"c:ingots/" + metal + "\"]",
                        casting.getAsJsonObject("result").get("common_tag").toString(), row + metal);
            }
        }
    }

    /** Issue #1250: Create's zinc ore, raw zinc and raw zinc block melt by tag, with the ore bonus. */
    @Test
    void zincMeltsFromEveryFormCreateTags() throws IOException {
        for (var form : Map.of("ores/zinc", 144, "raw_materials/zinc", 144, "storage_blocks/raw_zinc", 1296,
                "ingots/zinc", 144, "nuggets/zinc", 16, "storage_blocks/zinc", 1296).entrySet()) {
            JsonObject recipe = findMeltingTag("c:" + form.getKey());
            assertEquals("forgeweave:molten_zinc", recipe.get("fluid").getAsString(), form.getKey());
            assertEquals(form.getValue(), recipe.get("amount").getAsInt(), form.getKey());
            assertEquals(form.getKey().contains("ores") || form.getKey().contains("raw"), recipe.has("ore"), form.getKey());
        }
    }

    /** Every aluminium row takes both spellings of its tag, raw blocks and ingots included. */
    @Test
    void aluminiumMeltsUnderBothSpellings() throws IOException {
        int rows = 0;
        try (var files = Files.list(DATA.resolve("melting_recipe"))) {
            for (Path path : files.filter(p -> p.getFileName().toString().startsWith("aluminium_")).sorted().toList()) {
                var input = read("melting_recipe/" + path.getFileName()).get("input");
                if (path.getFileName().toString().equals("aluminium_crushed.json")) {
                    continue; // One Create item, not a tag.
                }
                Set<String> tags = new HashSet<>();
                input.getAsJsonObject().getAsJsonArray("children")
                        .forEach(tag -> tags.add(tag.getAsString().replace("#mekanism:", "#c:")));
                assertEquals(2, tags.size(), path.toString());
                assertEquals(1, tags.stream().map(tag -> tag.replace("aluminium", "aluminum")).distinct().count(), path.toString());
                rows++;
            }
        }
        assertEquals(12, rows);
    }

    /**
     * Issue #1250: a Create crushed ore is worth one ingot in a Standard Core, since crushing already
     * multiplied it, and more in a better core. It loads only with Create and with the metal's own gate, so it never melts into
     * a metal nothing can cast.
     */
    @Test
    void createCrushedOresMeltAtOneIngotBehindTheirMetalsOwnGate() throws IOException {
        Map<String, String> metals = Map.ofEntries(Map.entry("iron", "iron"), Map.entry("gold", "gold"),
                Map.entry("copper", "copper"), Map.entry("zinc", "zinc"), Map.entry("osmium", "osmium"),
                Map.entry("platinum", "platinum"), Map.entry("silver", "silver"), Map.entry("tin", "tin"),
                Map.entry("lead", "lead"), Map.entry("aluminium", "aluminum"), Map.entry("uranium", "uranium"),
                Map.entry("nickel", "nickel"));
        for (var metal : metals.entrySet()) {
            JsonObject recipe = read("melting_recipe/" + metal.getKey() + "_crushed.json");
            JsonObject clump = read("melting_recipe/" + metal.getKey() + "_clump.json");
            String item = "create:crushed_raw_" + metal.getValue();
            assertEquals(item, recipe.get("input").getAsString());
            assertEquals(144, recipe.get("amount").getAsInt(), item);
            assertFalse(recipe.has("ore"), item);
            assertTrue(recipe.get("processed_ore").getAsBoolean(), item);
            assertEquals(clump.get("fluid"), recipe.get("fluid"), item);
            assertEquals(clump.get("temperature"), recipe.get("temperature"), item);
            List<JsonElement> conditions = recipe.getAsJsonArray("neoforge:conditions").asList();
            assertEquals(item, conditions.getFirst().getAsJsonObject().get("value").getAsString());
            assertEquals(clump.has("neoforge:conditions") ? clump.getAsJsonArray("neoforge:conditions").asList() : List.of(),
                    conditions.subList(1, conditions.size()), item);
        }
    }

    /** Dusts, clumps, shards, crystals and every other row keep one yield in every core. */
    @Test
    void onlyCreateCrushedOresAreProcessedOres() throws IOException {
        try (var files = Files.list(DATA.resolve("melting_recipe"))) {
            for (Path path : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                assertEquals(path.getFileName().toString().endsWith("_crushed.json"),
                        read("melting_recipe/" + path.getFileName()).has("processed_ore"), path.toString());
            }
        }
    }

    /** Issue #1335: Create Nuclear makes a thorium ingot from 8 dusts and a dust from one raw thorium. */
    @Test
    void createNuclearThoriumIsNoCheaperThanInItsOwnMod() throws IOException {
        for (String row : List.of("dust", "raw", "ore")) {
            JsonObject recipe = read("melting_recipe/thorium_" + row + "_createnuclear.json");
            // An ore block drops 2 to 5 raw thorium.
            assertEquals(row.equals("ore") ? 144 / 8 * 7 / 2 : 144 / 8, recipe.get("amount").getAsInt(), row);
            assertEquals(!row.equals("dust"), recipe.has("ore") && recipe.get("ore").getAsBoolean(), row);
        }
    }

    /**
     * No two melting rows name the same tag or item, so no stack has two equally specific matches. Lithium's
     * two rows may, because one asks for the very item the other must not find.
     */
    @Test
    void noTwoMeltingRowsNameTheSameInput() throws IOException {
        Map<String, String> owners = new HashMap<>();
        try (var files = Files.list(DATA.resolve("melting_recipe"))) {
            for (Path path : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                for (String value : inputs(read("melting_recipe/" + path.getFileName()))) {
                    String other = owners.put(value, path.getFileName().toString());
                    assertTrue(other == null || neverBothLoad(other, path.getFileName().toString()), value + " is named by both " + other + " and " + path.getFileName());
                }
            }
        }
    }

    private static boolean neverBothLoad(String one, String other) throws IOException {
        List<JsonElement> first = read("melting_recipe/" + one).getAsJsonArray("neoforge:conditions").asList();
        List<JsonElement> second = read("melting_recipe/" + other).getAsJsonArray("neoforge:conditions").asList();
        return first.stream().anyMatch(condition -> second.contains(not(condition)))
                || second.stream().anyMatch(condition -> first.contains(not(condition)));
    }

    private static JsonObject not(JsonElement condition) {
        JsonObject not = new JsonObject();
        not.addProperty("type", "neoforge:not");
        not.add("value", condition);
        return not;
    }

    private static JsonObject findMeltingTag(String tag) throws IOException {
        try (var files = Files.list(DATA.resolve("melting_recipe"))) {
            for (Path path : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                JsonObject recipe = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                if (inputs(recipe).contains("#" + tag)) {
                    return recipe;
                }
            }
        }
        throw new AssertionError("Missing melting recipe for " + tag);
    }

    /** Every tag and item a row's input names, in a list or in a compound ingredient too. */
    private static List<String> inputs(JsonObject recipe) {
        JsonElement input = recipe.get("input");
        if (input.isJsonPrimitive()) {
            return List.of(input.getAsString());
        }
        JsonArray values = input.isJsonArray() ? input.getAsJsonArray() : input.getAsJsonObject().getAsJsonArray("children");
        return values.asList().stream().map(JsonElement::getAsString).toList();
    }

    private static JsonObject read(String relative) throws IOException {
        return JsonParser.parseString(Files.readString(DATA.resolve(relative))).getAsJsonObject();
    }
}
