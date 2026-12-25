package dev.gkissel.forgeweave.compat.scc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The shipped data for Super Cool Calculator's materials (issue #1331), which no test server can load. */
class SccMaterialsTest {

    @ParameterizedTest
    @CsvSource({"stellar_steel,scc:stellar_steel_ingot", "stellar_neutronium,scc:neutronium",
            "stellar_dark_matter,scc:dark_matter", "star_shard,scc:star_shard"})
    void everyMaterialNeedsItsItem(String id, String item) throws IOException {
        JsonObject material = read("material/" + id);
        assertEquals(item, material.getAsJsonArray("neoforge:conditions").get(0).getAsJsonObject().get("item").getAsString());
        assertEquals(item, material.getAsJsonObject("repair_item").get("item").getAsString());
        assertEquals(id.equals("star_shard"), !material.has("cast_only"), "only the star shard goes in the Part Builder");
    }

    @ParameterizedTest
    @ValueSource(strings = {"exo_helmet", "exo_chestplate", "exo_leggings", "exo_boots", "blade", "drill", "bow"})
    void stellarGearGivesBackItsTwoIngots(String gear) throws IOException {
        JsonObject recipe = read("melting_recipe/stellar_steel_" + gear);
        assertEquals("scc:stellar_" + gear, recipe.getAsJsonObject("input").get("item").getAsString());
        assertEquals("forgeweave:molten_stellar_steel", recipe.get("fluid").getAsString());
        assertEquals(288, recipe.get("amount").getAsInt());
        assertEquals("scc:stellar_" + gear,
                recipe.getAsJsonArray("neoforge:conditions").get(0).getAsJsonObject().get("item").getAsString());
    }

    @Test
    void theIngotCastPoursSccsOwnItemAndNothingElseIsPouredForIt() throws IOException {
        JsonObject ingot = read("casting_recipe/ingot_stellar_steel");
        assertTrue(ingot.toString().contains("scc:stellar_steel_ingot"), ingot.toString());
        assertFalse(exists("casting_recipe/nugget_stellar_steel") || exists("casting_recipe/block_stellar_steel"),
                "SCC has no stellar steel nugget or block");
    }

    private static boolean exists(String path) throws IOException {
        try (InputStream stream = open(path)) {
            return stream != null;
        }
    }

    private static JsonObject read(String path) throws IOException {
        try (InputStream stream = open(path)) {
            return JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static InputStream open(String path) {
        return SccMaterialsTest.class.getResourceAsStream("/data/forgeweave/forgeweave/" + path + ".json");
    }
}
