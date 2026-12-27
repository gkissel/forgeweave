package dev.gkissel.forgeweave.compat.extrautilities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The shipped data for the Extra Utilities materials (issue #1482), which no test server can load. */
class ExtraUtilitiesMaterialsTest {
    private static final String DATA = "/data/forgeweave/forgeweave/";

    @ParameterizedTest
    @CsvSource({"enchanted_metal,excessive_utilities:enchanted_ingot,euru:enchanted_ingot",
            "demon_metal,excessive_utilities:demon_ingot,euru:demon_metal_ingot",
            "evil_infused_iron,excessive_utilities:evil_infused_iron_ingot,euru:evil_infused_ingot"})
    void eitherModBringsTheMetalAndItsOwnIngotIsPoured(String id, String excessive, String reutilized) throws IOException {
        JsonObject gate = read(DATA + "material/" + id).getAsJsonArray("neoforge:conditions").get(0).getAsJsonObject();
        assertEquals("neoforge:or", gate.get("type").getAsString());
        List<String> items = new ArrayList<>();
        gate.getAsJsonArray("values").forEach(value -> items.add(value.getAsJsonObject().get("item").getAsString()));
        assertEquals(List.of(excessive, reutilized), items);

        JsonObject first = read(DATA + "casting_recipe/ingot_" + id);
        assertEquals(excessive, first.getAsJsonObject("result").get("id").getAsString());
        assertFalse(first.has("priority"), "Excessive Utilities' ingot wins when both are installed");
        JsonObject second = read(DATA + "casting_recipe/ingot_" + id + "_euru");
        assertEquals(reutilized, second.getAsJsonObject("result").get("id").getAsString());
        assertEquals(-1, second.get("priority").getAsInt());
    }

    @ParameterizedTest
    @CsvSource({"ingots/enchanted_metal,2", "nuggets/enchanted_metal,1", "storage_blocks/enchanted_metal,1",
            "ingots/demon_metal,2", "nuggets/demon_metal,1", "storage_blocks/demon_metal,2",
            "nuggets/unstable,1", "storage_blocks/unstable,1",
            "ingots/evil_infused_iron,2", "nuggets/evil_infused_iron,2", "storage_blocks/evil_infused_iron,2",
            "ingots/bedrockium,1", "storage_blocks/bedrockium,1"})
    void everyTagEntryIsOptional(String tag, int items) throws IOException {
        var values = read("/data/forgeweave/tags/item/" + tag).getAsJsonArray("values");
        assertEquals(items, values.size());
        for (JsonElement value : values) {
            assertFalse(value.getAsJsonObject().get("required").getAsBoolean(), tag + " breaks when a mod is missing");
        }
    }

    /** The item that explodes shares its id with the one that doesn't, so nothing may name it without components. */
    @Test
    void theUnstableIngotIsMatchedByComponentAndIsInNoTag() throws IOException {
        for (JsonObject ingot : List.of(read(DATA + "melting_recipe/unstable").getAsJsonObject("input"),
                read(DATA + "material/unstable").getAsJsonObject("repair_item"))) {
            assertEquals("neoforge:components", ingot.get("type").getAsString());
            assertTrue(ingot.get("strict").getAsBoolean());
            assertEquals(0, ingot.getAsJsonObject("components").size());
        }
        assertNull(ExtraUtilitiesMaterialsTest.class.getResource("/data/forgeweave/tags/item/ingots/unstable.json"));
    }

    /** Nine nuggets, one ingot and a ninth of a block are the same metal, so no form is a way to make more. */
    @ParameterizedTest
    @CsvSource({"enchanted_metal_ingot,144", "enchanted_metal_nugget,16", "enchanted_metal_block,1296",
            "demon_metal_ingot,144", "demon_metal_nugget,16", "demon_metal_block,1296",
            "unstable,144", "unstable_nugget,16", "unstable_block,1296",
            "evil_infused_iron_ingot,144", "evil_infused_iron_nugget,16", "evil_infused_iron_block,1296",
            "bedrockium_ingot,144", "bedrockium_block,1296"})
    void everyFormMeltsForWhatItCosts(String recipe, int amount) throws IOException {
        JsonObject melting = read(DATA + "melting_recipe/" + recipe);
        assertEquals(amount, melting.get("amount").getAsInt());
        assertFalse(melting.has("ore"));
        if (!recipe.endsWith("_ingot") && !recipe.equals("unstable")) {
            assertTrue(melting.get("neoforge:conditions").toString().contains("\"forgeweave:common_tag_filled\",\"tags\":["
                    + melting.getAsJsonObject("input").get("tag")), "without its item the book would list an empty tag");
        }
    }

    /**
     * The wood, the gem and the experience ingot are cut at the Part Builder and have no fluid. For experience
     * that is what keeps it from being poured back into nuggets, which give their experience back when used.
     */
    @ParameterizedTest
    @CsvSource({"magical_wood,excessive_utilities:magical_planks", "moon_stone,excessive_utilities:moon_stone",
            "experience,euru:ingot_o_experience"})
    void cutMaterialsNeverMelt(String id, String item) throws IOException {
        JsonObject material = read(DATA + "material/" + id);
        assertEquals(item, material.getAsJsonArray("neoforge:conditions").get(0).getAsJsonObject().get("item").getAsString());
        assertEquals(item, material.getAsJsonObject("repair_item").get("item").getAsString());
        assertFalse(material.has("cast_only"));
        for (String recipe : List.of("melting_recipe/" + id, "melting_recipe/" + id + "_ingot",
                "casting_recipe/ingot_" + id, "casting_recipe/pickaxe_head_" + id)) {
            assertNull(ExtraUtilitiesMaterialsTest.class.getResource(DATA + recipe + ".json"), recipe);
        }
    }

    /** Extra Utilities: Reutilized tags its steel as every mod does, so our steel rows have to stay on those tags. */
    @ParameterizedTest
    @CsvSource({"ingot,ingots", "nugget,nuggets", "block,storage_blocks"})
    void steelMeltsByCommonTag(String form, String family) throws IOException {
        assertTrue(read(DATA + "melting_recipe/steel_" + form).get("input").toString().contains("c:" + family + "/steel"));
    }

    private static JsonObject read(String path) throws IOException {
        try (InputStream stream = ExtraUtilitiesMaterialsTest.class.getResourceAsStream(path + ".json")) {
            return JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
