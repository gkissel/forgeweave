package dev.gkissel.forgeweave.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * The shipped data for L_Ender's Cataclysm, Born in Chaos and Caverns &amp; Chasms (issue #1485). The build
 * has none of the three mods, so {@code ModpackMaterialGameTests} covers their real items on a server that does.
 */
class ModpackMaterialsTest {
    @ParameterizedTest
    @CsvSource({"ancient_metal,cataclysm:ancient_metal_ingot,true", "black_steel,cataclysm:black_steel_ingot,true",
            "witherite,cataclysm:witherite_ingot,true", "lacrima,cataclysm:lacrima,false",
            "koboleton_bone,cataclysm:koboleton_bone,false", "dark_metal,born_in_chaos_v1:dark_metal_ingot,true",
            "monster_skin,born_in_chaos_v1:monster_skin,false", "spiny_shell,born_in_chaos_v1:spiny_shell,false",
            "necromium,caverns_and_chasms:necromium_ingot,true", "sanguine,caverns_and_chasms:living_flesh,false"})
    void everyMaterialNeedsItsItemAndOnlyMetalsAreCast(String id, String item, boolean metal) throws IOException {
        JsonObject material = read("material/" + id);
        assertEquals(item, material.getAsJsonArray("neoforge:conditions").get(0).getAsJsonObject().get("item").getAsString());
        assertEquals(metal, material.has("cast_only"), "a metal is cast, everything else goes in the Part Builder");
        for (String part : List.of("pickaxe_head", "bow_limb", "arrow_head")) {
            assertEquals(metal, exists("casting_recipe/" + part + "_" + id), part);
        }
    }

    /** Nine nuggets, an ingot and a ninth of a block are the same metal, melted or cast. */
    @ParameterizedTest
    @CsvSource({"ancient_metal,true", "black_steel,true", "witherite,false", "dark_metal,true"})
    void nuggetIngotAndBlockCastAtTheirMeltingPrice(String metal, boolean hasNugget) throws IOException {
        for (String form : List.of("nugget", "ingot", "block")) {
            String cast = "casting_recipe/" + form + "_" + metal;
            if (form.equals("nugget") && !hasNugget) {
                assertFalse(exists(cast), metal + " has no nugget");
                continue;
            }
            JsonObject pour = read(cast);
            JsonObject melt = read("melting_recipe/" + metal + (form.equals("ingot") ? "" : "_" + form));
            assertEquals(pour.getAsJsonObject("result").get("id"), melt.getAsJsonObject("input").get("item"), form);
            assertEquals(pour.get("amount"), melt.get("amount"), form);
            assertEquals(form.equals("nugget") ? 16 : form.equals("ingot") ? 144 : 1296, melt.get("amount").getAsInt(), form);
        }
    }

    /** Born in Chaos blasts a piece into a nugget and a pile of nine into an ingot, so they melt for the same. */
    @Test
    void darkMetalScrapGivesWhatTheModsOwnBlastingGives() throws IOException {
        assertEquals(16, read("melting_recipe/dark_metal_piece").get("amount").getAsInt());
        assertEquals(144, read("melting_recipe/dark_metal_pile").get("amount").getAsInt());
        assertFalse(read("melting_recipe/dark_metal_piece").has("ore"), "a scrap is no ore, so a better core gives no more of it");
    }

    /**
     * With Caverns &amp; Chasms one glass block becomes two float or frosted glass, and eight of those become
     * eight ornate glass. The mod also tags amethyst blocks as ore. Rows that name the items win over the tag rows, so nothing melts for more than it cost.
     */
    @Test
    void cavernsAndChasmsGlassAndAmethystMeltForWhatTheyCost() throws IOException {
        int glass = read("melting_recipe/glass").get("amount").getAsInt();
        JsonObject block = read("melting_recipe/glass_caverns_and_chasms");
        assertEquals(glass / 2, block.get("amount").getAsInt(), "one glass makes two");
        assertEquals(block.get("amount").getAsInt() * 6 / 16, read("melting_recipe/glass_pane_caverns_and_chasms").get("amount").getAsInt(),
                "six blocks make 16 panes");
        assertEquals(read("melting_recipe/amethyst_block").get("amount"), read("melting_recipe/amethyst_block_caverns_and_chasms").get("amount"));
        for (String row : List.of("glass", "glass_pane", "amethyst_block")) {
            JsonObject melt = read("melting_recipe/" + row + "_caverns_and_chasms");
            assertEquals("caverns_and_chasms", melt.getAsJsonArray("neoforge:conditions").get(0).getAsJsonObject().get("modid").getAsString());
            assertFalse(melt.get("input").toString().contains("tag"), "only a row that names items beats the tag row");
        }
    }

    /** Dark metal is a netherite metal that hits hard, black steel a diamond one that mines without pause. */
    @Test
    void darkMetalAndBlackSteelAreNoTwins() throws IOException {
        JsonObject dark = read("material/dark_metal");
        JsonObject black = read("material/black_steel");
        assertEquals("minecraft:incorrect_for_netherite_tool", dark.get("incorrect_for_tool").getAsString());
        assertEquals("minecraft:incorrect_for_diamond_tool", black.get("incorrect_for_tool").getAsString());
        assertTrue(dark.getAsJsonObject("head").get("attack_damage").getAsFloat()
                > black.getAsJsonObject("head").get("attack_damage").getAsFloat() + 2.0F);
        assertFalse(dark.get("traits").equals(black.get("traits")));
    }

    /** The mod makes an ancient metal helmet and chestplate only, so only those two have to match it. */
    @Test
    void ancientMetalLeggingsAndBootsHoldTheirGroundLess() throws IOException {
        JsonObject plating = read("material/ancient_metal").getAsJsonObject("plating");
        for (String slot : List.of("helmet", "chestplate", "leggings", "boots")) {
            float expected = slot.equals("helmet") || slot.equals("chestplate") ? 0.25F : 0.1F;
            assertEquals(expected, plating.getAsJsonObject(slot).get("knockback_resistance").getAsFloat(), slot);
        }
    }

    @Test
    void koboletonBoneMakesTheSameArrowShaftAsBone() throws IOException {
        JsonObject koboleton = read("material/koboleton_bone");
        JsonObject bone = read("material/bone");
        assertEquals(bone.get("shaft"), koboleton.get("shaft"));
        assertEquals(bone.getAsJsonObject("traits").get("shaft"), koboleton.getAsJsonObject("traits").get("shaft"));
    }

    private static boolean exists(String path) {
        return ModpackMaterialsTest.class.getResource("/data/forgeweave/forgeweave/" + path + ".json") != null;
    }

    private static JsonObject read(String path) throws IOException {
        try (InputStream stream = ModpackMaterialsTest.class.getResourceAsStream("/data/forgeweave/forgeweave/" + path + ".json")) {
            return JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
