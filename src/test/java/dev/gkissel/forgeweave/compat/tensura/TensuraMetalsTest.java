package dev.gkissel.forgeweave.compat.tensura;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The shipped data for the metals of Tensura: Reincarnated (issue #1735). No test server has the mod. */
class TensuraMetalsTest {
    private static final String DATA = "/data/forgeweave/forgeweave/";

    @ParameterizedTest
    @CsvSource({"ingots/silver,tensura:silver_ingot", "nuggets/silver,tensura:silver_nugget",
            "storage_blocks/silver,tensura:silver_block", "raw_materials/silver,tensura:raw_silver",
            "storage_blocks/raw_silver,tensura:raw_silver_block",
            "ores/silver,tensura:silver_ore tensura:deepslate_silver_ore"})
    void theSilverIsInItsTagsAndOptional(String tag, String items) throws IOException {
        assertOptional(tag, List.of(items.split(" ")));
    }

    /** Each metal opens with the mod or with any other that tags such an ingot, and every form is one metal's. */
    @ParameterizedTest
    @ValueSource(strings = {"low_magisteel", "high_magisteel", "pure_magisteel", "mithril", "orichalcum", "adamantite", "hihiirokane"})
    void everyMetalMeltsAndCastsAsItself(String metal) throws IOException {
        assertOptional("ingots/" + metal, List.of("tensura:" + metal + "_ingot"));
        assertOptional("nuggets/" + metal, List.of("tensura:" + metal + "_nugget"));
        assertOptional("storage_blocks/" + metal, List.of("tensura:" + metal + "_block"));

        JsonObject gate = read(DATA + "material/" + metal + ".json").getAsJsonArray("neoforge:conditions").get(0).getAsJsonObject();
        assertEquals("tensura:" + metal + "_ingot", gate.getAsJsonArray("values").get(0).getAsJsonObject().get("item").getAsString());
        assertEquals("c:ingots/" + metal, gate.getAsJsonArray("values").get(1).getAsJsonObject().getAsJsonArray("tags").get(0).getAsString());

        // A grade of magisteel that shared a fluid would let a low ingot come out of the cast as a pure one.
        String fluid = "forgeweave:molten_" + metal;
        for (String form : List.of("ingot,144", "nugget,16", "block,1296")) {
            JsonObject melting = read(DATA + "melting_recipe/" + metal + "_" + form.split(",")[0] + ".json");
            assertEquals(fluid, melting.get("fluid").getAsString());
            assertEquals(Integer.parseInt(form.split(",")[1]), melting.get("amount").getAsInt(), metal + " " + form);
        }
        JsonObject ingot = read(DATA + "casting_recipe/ingot_" + metal + ".json");
        assertEquals(fluid, ingot.get("fluid").getAsString());
        assertEquals("tensura:" + metal + "_ingot", ingot.getAsJsonObject("result").get("id").getAsString());
    }

    /** The mod refines a shard into a nugget of pure magisteel, and nine shards make the block. */
    @ParameterizedTest
    @CsvSource({"pure_magisteel_ore,16", "pure_magisteel_raw,16", "pure_magisteel_raw_block,144"})
    void magicOreIsAnOreOfPureMagisteel(String recipe, int amount) throws IOException {
        JsonObject melting = read(DATA + "melting_recipe/" + recipe + ".json");
        assertEquals("forgeweave:molten_pure_magisteel", melting.get("fluid").getAsString());
        assertEquals(amount, melting.get("amount").getAsInt());
        assertTrue(melting.get("ore").getAsBoolean(), recipe + " must take the core's ore bonus");
    }

    private static void assertOptional(String tag, List<String> items) throws IOException {
        List<String> found = new ArrayList<>();
        for (JsonElement value : read("/data/c/tags/item/" + tag + ".json").getAsJsonArray("values")) {
            JsonObject entry = value.getAsJsonObject();
            assertFalse(entry.get("required").getAsBoolean(), tag + " breaks without the mod");
            found.add(entry.get("id").getAsString());
        }
        assertEquals(items, found);
    }

    private static JsonObject read(String path) throws IOException {
        try (InputStream in = TensuraMetalsTest.class.getResourceAsStream(path)) {
            assertNotNull(in, path + " does not ship");
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
