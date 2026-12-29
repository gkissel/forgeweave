package dev.gkissel.forgeweave.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;

/**
 * docs/SCOPE.md D-M8-29: dirty dust and Create's crushed ores give more metal under a better core, and no
 * other processed form does. {@code MeltingFormsGameTests} covers the metals whose forms have no row.
 */
class ProcessedOreTest {
    private static final Path ROOT = LocalizationAuditTest.projectRoot();
    private static final Path MAIN = ROOT.resolve("src/main/resources/data");
    private static final Path GENERATED = ROOT.resolve("src/generated/resources/data");

    private static final String DIRTY_DUST = "(c|mekanism):dirty_dusts/.+";
    private static final String CRUSHED = "create:crushed_raw_.+";
    private static final String FLAT = "(c|mekanism):(clumps|shards|crystals|dusts|small_dusts|tiny_dusts|ingots|nuggets|plates)/.+";

    /** Where a recipe says what it makes, in our own recipes and the other mods' we write. */
    private static final Set<String> OUTPUTS = Set.of("output", "outputs", "result", "results", "item_output", "secondaries");

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void onlyDirtyDustAndCrushedOreScaleAsProcessedOre() throws IOException {
        int dirty = 0;
        int crushed = 0;
        int flat = 0;
        for (Path path : json(MAIN.resolve("forgeweave/forgeweave/melting_recipe"))) {
            JsonObject row = parse(path);
            List<String> inputs = names(row.get("input"));
            boolean isDirty = inputs.stream().allMatch(name -> name.matches(DIRTY_DUST));
            boolean isCrushed = inputs.stream().allMatch(name -> name.matches(CRUSHED));
            assertEquals(isDirty || isCrushed, flag(row, "processed_ore"), path.toString());
            if (isDirty || isCrushed) {
                assertEquals(List.of(144, 192, 240, 288), perCore(row), path.toString());
            } else if (inputs.stream().anyMatch(name -> name.matches(FLAT))) {
                assertFalse(flag(row, "ore"), path.toString());
                assertEquals(1, perCore(row).stream().distinct().count(), path.toString());
                flat++;
            }
            dirty += isDirty ? 1 : 0;
            crushed += isCrushed ? 1 : 0;
        }
        assertEquals(16, dirty, "one dirty dust for each metal with an ore row");
        assertEquals(12, crushed, "Create's own crushed ores");
        assertTrue(flat > 200, "expected to walk the ingots, dusts and clumps, found " + flat);
    }

    /**
     * Nothing of ours turns refined metal into a dirty dust, or into a step of the chain that leads to one.
     * Otherwise a Nether Core or better would double an ingot forever.
     */
    @Test
    void ourOwnRecipesStartEveryOreChainFromAnOre() throws IOException {
        // A fulmenite crystal is what fulmenite ore drops, and DustRecipeTest checks that nothing makes one from metal.
        Map<String, String> allowed = Map.of(
                "dirty_dust", "c:clumps/.+",
                "clump", "c:gems/fulmenite|c:(ores|raw_materials|shards)/.+|c:storage_blocks/raw_.+|mekanism:oxygen",
                "shard", "c:gems/fulmenite|c:(ores|raw_materials|crystals)/.+|c:storage_blocks/raw_.+|mekanism:hydrogen_chloride");
        int checked = 0;
        List<Path> recipes = new ArrayList<>();
        for (Path data : List.of(MAIN, GENERATED)) {
            recipes.addAll(json(data.resolve("forgeweave/recipe")));
            recipes.addAll(json(data.resolve("forgeweave/forgeweave/casting_recipe")));
        }
        for (Path path : recipes) {
            JsonObject recipe = parse(path);
            List<String> made = new ArrayList<>();
            List<String> used = new ArrayList<>();
            recipe.asMap().forEach((key, value) -> {
                if (OUTPUTS.contains(key)) {
                    made.addAll(names(value));
                } else if (!key.equals("type") && !key.equals("neoforge:conditions")) {
                    used.addAll(names(value));
                }
            });
            assertTrue(made.stream().noneMatch(name -> name.matches(CRUSHED)), path + " makes a crushed ore");
            for (var form : allowed.entrySet()) {
                // Our own ore-chain items: "forgeweave:shard" is the leftover of a Part Builder, not one of them.
                if (made.stream().anyMatch(name -> name.matches("forgeweave:.+_" + form.getKey() + "|c:" + form.getKey() + "s/.+"))
                        && made.stream().noneMatch(name -> name.matches("forgeweave:.*cast_shard|forgeweave:pattern_shard"))) {
                    assertFalse(used.isEmpty(), path.toString());
                    used.forEach(name -> assertTrue(name.matches(form.getValue()), path + " makes a " + form.getKey() + " from " + name));
                    checked++;
                }
            }
        }
        assertEquals(13 * 4 + 12 * 4 + 2, checked,
                "four recipes for each of the 13 metal ores, four for each raw ore and its block, two for the fulmenite crystal");
    }

    private static List<Integer> perCore(JsonObject row) {
        // Only the amount and the flags matter to the yield.
        MeltingRecipe recipe = new MeltingRecipe(null, null, row.get("amount").getAsInt(), 1000,
                flag(row, "ore"), flag(row, "processed_ore"), Optional.empty());
        return Arrays.stream(SmelteryCore.values())
                .map(core -> SmelteryControllerBlockEntity.meltAmount(recipe, core.yieldMultiplier())).toList();
    }

    private static boolean flag(JsonObject row, String name) {
        return row.has(name) && row.get(name).getAsBoolean();
    }

    /** Every tag and item an ingredient or a result names, however deep, without the {@code #} of a tag. */
    private static List<String> names(JsonElement element) {
        if (element.isJsonPrimitive()) {
            String text = element.getAsString();
            return text.contains(":") ? List.of(text.replace("#", "")) : List.of();
        }
        Stream<JsonElement> children = element.isJsonArray() ? element.getAsJsonArray().asList().stream()
                : element.getAsJsonObject().entrySet().stream()
                        .filter(entry -> !entry.getKey().endsWith("type")).map(Map.Entry::getValue);
        return children.flatMap(child -> names(child).stream()).toList();
    }

    private static List<Path> json(Path directory) throws IOException {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> files = Files.walk(directory)) {
            return files.filter(path -> path.toString().endsWith(".json")).sorted().toList();
        }
    }

    private static JsonObject parse(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }
}
