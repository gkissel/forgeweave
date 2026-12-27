package dev.gkissel.forgeweave.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.apache.commons.lang3.math.Fraction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;

/**
 * Every shipped plate and gear row against the melting row of its metal, in both directions, for the mods
 * that are not installed here too. {@code PlateGearCastingGameTests} runs the rows that load.
 */
class PlateGearCastingTest {
    private static final Path DATA = projectRoot()
            .resolve("src/main/resources/data/forgeweave/forgeweave");

    /** Ours, one that charges the usual price, and the four that make a gear from less than four ingots. */
    private static final List<String> MODS = List.of("forgeweave", "alltheores", "energizedpower",
            "modern_industrialization", "eternalores", "mifa");

    private static final Map<String, Integer> INGOTS = Map.of("plate", 1, "gear", 4);

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** Whichever mod's plate or gear a row picks, it charges exactly what that item melts back into. */
    @Test
    void everyRowChargesWhatItsItemMeltsInto() {
        Map<String, JsonObject> melts = rows("melting_recipe");
        int checked = 0;
        for (var entry : rows("casting_recipe").entrySet()) {
            JsonObject row = entry.getValue();
            String form = form(row);
            if (form == null) {
                continue;
            }
            String cast = row.getAsJsonObject("cast").get("item").getAsString();
            boolean clay = cast.contains(":clay_");
            assertEquals("table", row.get("station").getAsString(), entry.getKey());
            assertEquals(clay, row.has("consumes_cast") && row.get("consumes_cast").getAsBoolean(), entry.getKey());
            JsonArray tags = tags(row);
            assertTrue(row.getAsJsonArray("neoforge:conditions").contains(waitsFor(row)), entry.getKey() + " must wait for an item");
            for (JsonElement tag : tags) {
                String metal = tag.getAsString().substring(("c:" + form + "s/").length());
                JsonObject melt = melts.entrySet().stream()
                        .filter(found -> found.getValue().get("fluid").equals(row.get("fluid")))
                        .filter(found -> ingotTags(found.getValue()).contains("c:ingots/" + metal)
                                || found.getKey().equals(metal) || found.getKey().equals(metal + "_ingot"))
                        .map(Map.Entry::getValue).findFirst()
                        .orElseThrow(() -> new AssertionError(entry.getKey() + ": no " + metal + " ingot melts into its fluid"));
                int ingot = melt.get("amount").getAsInt();
                assertEquals(ingot * INGOTS.get(form), row.get("amount").getAsInt(), entry.getKey());
                for (String mod : MODS) {
                    Fraction price = MeltingForms.shareOfUsualPrice(mod, List.of(ResourceLocation.parse(tag.getAsString())))
                            .multiplyBy(Fraction.getFraction(row.get("amount").getAsInt(), 1));
                    int back = MeltingForms.priceOf(mod, tag.getAsString(), ingot).orElseThrow();
                    assertEquals(Fraction.getFraction(back, 1), price, entry.getKey() + " from " + mod);
                    checked++;
                }
            }
        }
        assertTrue(checked > 3000, "expected every metal's four rows, checked " + checked);
    }

    /** Every metal whose ingot melts by its common tag pours a plate and a gear, through both casts, under its own gate. */
    @Test
    void everyMetalThatMeltsPoursAPlateAndAGear() {
        Map<String, JsonObject> casts = rows("casting_recipe");
        List<String> missing = new ArrayList<>();
        int metals = 0;
        for (var entry : rows("melting_recipe").entrySet()) {
            JsonObject melt = entry.getValue();
            for (String tag : ingotTags(melt)) {
                metals++;
                for (String form : INGOTS.keySet()) {
                    String made = tag.replace("c:ingots/", "c:" + form + "s/");
                    for (String cast : List.of("forgeweave:cast_" + form, "forgeweave:clay_cast_" + form)) {
                        long found = casts.values().stream().filter(row -> form.equals(form(row))
                                && row.getAsJsonObject("cast").get("item").getAsString().equals(cast)
                                && row.get("fluid").equals(melt.get("fluid"))
                                && tags(row).toString().contains('"' + made + '"')
                                && row.getAsJsonArray("neoforge:conditions").asList().containsAll(gate(melt))).count();
                        if (found != 1) {
                            missing.add(entry.getKey() + ": " + found + " rows pour " + made + " through " + cast);
                        }
                    }
                }
            }
        }
        assertEquals(List.of(), missing);
        assertTrue(metals > 120, "expected the whole roster, found " + metals);
    }

    /** What the pour charges for each surveyed mod's gear. A plate is one ingot everywhere. */
    @Test
    void aGearCostsWhatItsModPaysForIt() {
        for (var gear : Map.of("forgeweave", 576, "enderio", 576, "modern_industrialization", 288, "energizedpower", 288,
                "eternalores", 144, "mifa", 144).entrySet()) {
            assertEquals(Fraction.getReducedFraction(gear.getValue(), 576),
                    MeltingForms.shareOfUsualPrice(gear.getKey(), List.of(ResourceLocation.parse("c:gears/iron"))), gear.getKey());
            assertEquals(Fraction.ONE,
                    MeltingForms.shareOfUsualPrice(gear.getKey(), List.of(ResourceLocation.parse("c:plates/iron"))), gear.getKey());
        }
    }

    /**
     * The tags a row pours from. Elementarium ships no tag files for {@code common_tag} to read, so its rows
     * name {@code elementarium:palladium_plate}, which the mod puts in {@code c:plates/palladium} itself.
     */
    private static JsonArray tags(JsonObject row) {
        JsonObject result = row.getAsJsonObject("result");
        if (result.has("common_tag")) {
            return result.getAsJsonArray("common_tag");
        }
        JsonArray tags = new JsonArray();
        String id = result.has("id") ? result.get("id").getAsString() : "";
        for (String form : INGOTS.keySet()) {
            if (id.startsWith("elementarium:") && id.endsWith("_" + form)) {
                tags.add("c:" + form + "s/" + id.substring("elementarium:".length(), id.length() - form.length() - 1));
            }
        }
        return tags;
    }

    /** {@code plate} or {@code gear} for a row that pours one of those, else {@code null}. */
    private static String form(JsonObject row) {
        JsonArray tags = tags(row);
        if (tags.isEmpty()) {
            return null;
        }
        String tag = tags.get(0).getAsString();
        return INGOTS.keySet().stream().filter(form -> tag.startsWith("c:" + form + "s/")).findFirst().orElse(null);
    }

    private static List<String> ingotTags(JsonObject melt) {
        JsonElement input = melt.get("input");
        List<JsonElement> values = input.isJsonArray() ? input.getAsJsonArray().asList() : List.of(input);
        return values.stream().map(JsonElement::getAsJsonObject).filter(value -> value.has("tag"))
                .map(value -> value.get("tag").getAsString()).filter(tag -> tag.startsWith("c:ingots/")).toList();
    }

    private static List<JsonElement> gate(JsonObject melt) {
        List<JsonElement> gate = melt.has("neoforge:conditions") ? melt.getAsJsonArray("neoforge:conditions").asList() : List.of();
        if (melt.get("fluid").getAsString().equals("forgeweave:molten_elementarium_palladium")) {
            // Elementarium or Galosphere, and each has its own rows (issue #1485). This is Galosphere's half.
            return List.of(gate.getFirst().getAsJsonObject().getAsJsonArray("values").get(1));
        }
        return gate;
    }

    /** The condition that keeps a row out while nothing it could pour is there. */
    private static JsonObject waitsFor(JsonObject row) {
        JsonObject result = row.getAsJsonObject("result");
        JsonObject condition = new JsonObject();
        if (result.has("id")) {
            condition.addProperty("type", "neoforge:item_exists");
            condition.add("item", result.get("id"));
        } else {
            condition.addProperty("type", "forgeweave:common_tag_filled");
            condition.add("tags", result.get("common_tag"));
        }
        return condition;
    }

    private static Path projectRoot() {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            if (Files.exists(dir.resolve("settings.gradle"))) {
                return dir;
            }
        }
        throw new AssertionError("no settings.gradle above " + Path.of("").toAbsolutePath());
    }

    private static Map<String, JsonObject> rows(String registry) {
        Map<String, JsonObject> rows = new TreeMap<>();
        try (Stream<Path> files = Files.list(DATA.resolve(registry))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".json")).toList()) {
                rows.put(file.getFileName().toString().replace(".json", ""),
                        JsonParser.parseString(Files.readString(file)).getAsJsonObject());
            }
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
        return rows;
    }
}
