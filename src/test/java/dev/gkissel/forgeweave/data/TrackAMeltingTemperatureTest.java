package dev.gkissel.forgeweave.data;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

/**
 * Issue #954: every Track A (existence-gated, other-mod) melting recipe -- identified the same way
 * {@code scripts/generate_compat_smeltery.py} itself does, by a {@code neoforge:conditions} row --
 * must carry an explicit {@code temperature} keyed to its material's tool tier and the fuel ladder
 * (lava 1300, blazing blood 1500, molten magma 1700, brimspar 1900, pyrealloy 2100), rather than the
 * per-form value {@link dev.gkissel.forgeweave.recipe.MeltingRecipe#calcTemperature} would otherwise
 * derive from the output fluid's own temperature and the item amount -- which landed nearly every
 * modded ingot inside lava's reach regardless of tier, since only a full block ever reached the
 * fluid's own temperature and an ingot only reached about half of it.
 *
 * <p>Mirrors {@code scripts/_compat_smeltery_data.py}'s {@code TIER_MELT_TEMPERATURE} /
 * {@code MATERIAL_MELT_TEMPERATURE_OVERRIDES} tables -- the single source of truth the generator
 * itself reads -- so an edit to one side that forgets the other fails here instead of at review.
 */
class TrackAMeltingTemperatureTest {

    /** Mirrors {@code scripts/_compat_smeltery_data.py}'s {@code TIER_MELT_TEMPERATURE}. */
    private static final Map<String, Integer> TIER_MELT_TEMPERATURE = Map.of(
            "minecraft:incorrect_for_stone_tool", 1200,
            "minecraft:incorrect_for_iron_tool", 1200,
            "minecraft:incorrect_for_diamond_tool", 1400,
            "minecraft:incorrect_for_netherite_tool", 1600,
            "forgeweave:incorrect_for_hardcinder_tool", 1800,
            "forgeweave:incorrect_for_warspar_tool", 1800,
            "forgeweave:incorrect_for_resonite_tool", 2000);

    /** Mirrors {@code scripts/_compat_smeltery_data.py}'s {@code MATERIAL_MELT_TEMPERATURE_OVERRIDES}. */
    private static final Map<String, Integer> MATERIAL_MELT_TEMPERATURE_OVERRIDES = Map.of(
            "draconium_awakened", 1800,
            "emberweld", 1800,
            "starweld", 2000,
            "voidweld", 2000,
            // #993: atomic matter alloy's resonite-tier tag now has a tier row too, at the same 2000.
            "atomic_matter_alloy", 2000,
            // #1331: Super Cool Calculator's two late star tiers.
            "stellar_neutronium", 1800,
            "stellar_dark_matter", 2000);

    /** Mirrors {@code scripts/generate_common_metal_recipes.py}: metals with no tool material to take a tier from (#1277, #1335). */
    private static final Map<String, Integer> METALS_WITHOUT_A_MATERIAL = Map.ofEntries(
            Map.entry("lumium", 1200), Map.entry("signalum", 1200), Map.entry("cast_iron", 1200),
            Map.entry("antimony", 1200), Map.entry("lithium", 1200),
            Map.entry("enderium", 1400), Map.entry("stainless_steel", 1400), Map.entry("plutonium", 1400),
            Map.entry("nethersteel", 1400), Map.entry("obdurium", 1400), Map.entry("thorium", 1400));

    /**
     * The generator's own {@code form_suffix}: a melting recipe file is named {@code
     * <material_id><suffix>.json}, so stripping a known suffix recovers the material id that names
     * the material JSON to look its tier up in. ponytail: fixed-suffix stripping rather than a real
     * grammar, matches the exact four suffixes the generator ever writes, plus {@code _eternalores}
     * (issue #1031, D-M8-21), which the 1.0.0 cast-only fix retired from the melting tree: the
     * generator now writes quartz_enriched_iron's Eternal Ores tag row as {@code
     * quartz_enriched_iron_ingot.json}. Kept so a hand-written row under the old name still resolves.
     */
    private static final List<String> FORM_SUFFIXES = List.of("_raw_block", "_tiny_dust",
            "_dirty_dust", "_ingot", "_nugget", "_block", "_raw", "_ore", "_dust", "_clump",
            "_shard", "_crystal", "_fragment", "_gravel", "_crushed", "_eternalores",
            // Super Cool Calculator's gear, which melts back into its stellar steel (#1331).
            "_exo_helmet", "_exo_chestplate", "_exo_leggings", "_exo_boots", "_blade", "_drill", "_bow",
            // Born in Chaos' small dark metal scrap and the pile made of nine (#1485).
            "_piece", "_pile");

    /** The always-present metals whose only conditioned row is the Create crushed ore (issue #1250). */
    private static final List<String> NATIVE_CRUSHED = List.of("iron", "gold", "copper");

    @Test
    void everyTrackAMeltingRecipeCarriesItsTableTemperature() throws IOException {
        Path root = LocalizationAuditTest.projectRoot();
        Path meltingDir = root.resolve("src/main/resources/data/forgeweave/forgeweave/melting_recipe");
        Path materialDir = root.resolve("src/main/resources/data/forgeweave/forgeweave/material");

        List<String> failures = new ArrayList<>();
        int trackACount = 0;
        try (Stream<Path> files = Files.list(meltingDir)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                JsonObject recipe = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
                if (!recipe.has("neoforge:conditions") || isGatedOnItsOwnInputOnly(recipe)) {
                    continue; // Not gated on another mod -- Track B and vanilla recipes are untouched (#954).
                }
                if (recipe.getAsJsonArray("neoforge:conditions").toString().contains("\"modid\":\"caverns_and_chasms\"")) {
                    continue; // Vanilla rails and chains, cheaper with that mod. Iron and gold keep their own heat.
                }
                String materialId = materialIdFor(file.getFileName().toString());
                if (NATIVE_CRUSHED.contains(materialId)) {
                    continue; // Gated on Create's item only; the metal derives its heat like its other forms.
                }
                trackACount++;

                int expected = expectedTemperature(materialId, materialDir);

                if (!recipe.has("temperature")) {
                    failures.add(file.getFileName() + ": missing an explicit temperature (expected " + expected + ")");
                } else if (recipe.get("temperature").getAsInt() != expected) {
                    failures.add(file.getFileName() + ": temperature " + recipe.get("temperature").getAsInt()
                            + ", expected " + expected + " for material " + materialId);
                }
            }
        }

        assertTrue(trackACount > 0, "expected to find at least one Track A (neoforge:conditions) melting recipe");
        assertTrue(failures.isEmpty(), "Track A melting recipe(s) off the #954 temperature table:\n"
                + String.join("\n", failures));
    }

    /** One of our own dusts, whose row goes only when its toggle is off and nobody else fills the tag (#1370). */
    private static boolean isGatedOnItsOwnInputOnly(JsonObject recipe) {
        JsonObject gate = new JsonObject();
        gate.addProperty("type", "forgeweave:common_tag_filled");
        JsonArray tags = new JsonArray();
        tags.add(recipe.get("input").isJsonObject() ? recipe.getAsJsonObject("input").get("tag") : null);
        gate.add("tags", tags);
        JsonArray only = new JsonArray();
        only.add(gate);
        return recipe.getAsJsonArray("neoforge:conditions").equals(only);
    }

    private static String materialIdFor(String fileName) {
        String stem = fileName.substring(0, fileName.length() - ".json".length());
        stem = stem.replace("_immersiveengineering", "").replace("_createnuclear", "")
                .replace("_createmetallurgy", "");
        for (String suffix : FORM_SUFFIXES) {
            if (stem.endsWith(suffix)) {
                return stem.substring(0, stem.length() - suffix.length());
            }
        }
        return stem;
    }

    private static int expectedTemperature(String materialId, Path materialDir) throws IOException {
        Integer override = MATERIAL_MELT_TEMPERATURE_OVERRIDES.get(materialId);
        if (override != null) {
            return override;
        }
        Integer own = METALS_WITHOUT_A_MATERIAL.get(materialId);
        if (own != null) {
            return own;
        }
        Path materialJson = materialDir.resolve(materialId + ".json");
        assertTrue(Files.isRegularFile(materialJson), "expected a material JSON for " + materialId + " at " + materialJson);
        JsonObject material = JsonParser.parseString(Files.readString(materialJson, StandardCharsets.UTF_8)).getAsJsonObject();
        String tier = material.get("incorrect_for_tool").getAsString();
        Integer temperature = TIER_MELT_TEMPERATURE.get(tier);
        assertTrue(temperature != null, "no #954 tier-temperature table entry for " + tier + " (material " + materialId + ")");
        return temperature;
    }
}
