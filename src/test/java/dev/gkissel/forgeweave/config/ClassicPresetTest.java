package dev.gkissel.forgeweave.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import com.google.gson.JsonParser;

import net.neoforged.neoforge.common.ModConfigSpec;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.gkissel.forgeweave.material.MaterialFamily;

/**
 * Issue #1336: the classic preset must cover every on/off option. Each boolean option is either in
 * {@link ForgeweaveConfig#CLASSIC_OFF} or named in {@link #CLASSIC_KEEPS} below, so a new toggle
 * fails here until someone decides whether Tinkers' Construct 2 had it.
 */
class ClassicPresetTest {

    /**
     * Options the preset leaves alone. Upstream 1.12 options and families upstream had, plus the
     * recipe viewer, the block overlays and the two pack-authoring hooks: upstream shipped JEI,
     * Waila and CraftTweaker support, so these are the modern stand-ins rather than new content.
     */
    private static final Set<String> CLASSIC_KEEPS = Set.of(
            // general: upstream 1.12 Config options
            "ALLOW_VANILLA_ENCHANTING", "REUSE_STENCILS", "CHESTS_KEEP_INVENTORY", "SPAWN_WITH_BOOK",
            "OBSIDIAN_ALLOY", "ADD_FLINT_RECIPE", "LEATHER_DRYING_RECIPE", "MATCH_VANILLA_SLIMEBLOCK", "ENABLE_CLAY_CASTS",
            "CRAFT_CASTABLE_MATERIALS",
            // content: families upstream had, weapon shapes of our own among them, and a behaviour option rather than a family
            "HARVEST_TOOLS", "MELEE_WEAPONS", "RANGED_WEAPONS", "THROWING_WEAPONS", "GADGETS", "SMELTERY", "MODIFIERS",
            "RETURN_EXCHANGED_PARTS",
            // content: a pack's own choice, off unless somebody switches it on
            "DISABLE_REPLACED_GEAR", "REPLACED_GEAR_FAKE_PLAYERS",
            // compat: viewer, overlays and pack authoring
            "EMI_PLUGIN", "OVERLAYS", "KUBEJS_TRAITS", "MODIFIER_DEFINITIONS",
            // worldgen: upstream 1.12 options
            "GEN_COBALT", "GEN_ARDITE", "GEN_SLIME_ISLANDS", "GEN_ISLANDS_IN_SUPERFLAT",
            "SLIME_ISLANDS_ONLY_IN_SURFACE_WORLDS");

    @Test
    void everyBooleanOptionIsEitherTurnedOffOrExplicitlyKept() throws IllegalAccessException {
        Map<Object, String> names = new HashMap<>();
        for (Field field : ForgeweaveConfig.class.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == ModConfigSpec.BooleanValue.class) {
                names.put(field.get(null), field.getName());
            }
        }
        Set<String> off = new TreeSet<>();
        ForgeweaveConfig.CLASSIC_OFF.forEach(value -> off.add(names.get(value)));

        Set<String> overlap = new TreeSet<>(off);
        overlap.retainAll(CLASSIC_KEEPS);
        assertEquals(Set.of(), overlap, "an option cannot be both turned off and kept by the classic preset");

        Set<String> covered = new TreeSet<>(off);
        covered.addAll(CLASSIC_KEEPS);
        covered.add("CLASSIC");
        assertEquals(new TreeSet<>(names.values()), covered,
                "every boolean option must be in ForgeweaveConfig.CLASSIC_OFF or ClassicPresetTest.CLASSIC_KEEPS");
    }

    /** The Worktable, borderless glass, the glass panes, the Caster, the decorative seared blocks and the seared looks go; Embossing is in 1.12, so the toggle that gates it stays. */
    @Test
    void theWorktableAndBorderlessGlassGoButEmbossingStays() {
        assertTrue(ForgeweaveConfig.CLASSIC_OFF.contains(ForgeweaveConfig.MODIFIER_WORKTABLE));
        assertTrue(ForgeweaveConfig.CLASSIC_OFF.contains(ForgeweaveConfig.BORDERLESS_GLASS));
        assertTrue(ForgeweaveConfig.CLASSIC_OFF.contains(ForgeweaveConfig.CLEAR_GLASS_PANES));
        assertTrue(ForgeweaveConfig.CLASSIC_OFF.contains(ForgeweaveConfig.SEARED_CASTER));
        assertTrue(ForgeweaveConfig.CLASSIC_OFF.contains(ForgeweaveConfig.DECORATIVE_SEARED_BLOCKS));
        assertTrue(ForgeweaveConfig.CLASSIC_OFF.contains(ForgeweaveConfig.SEARED_LOOKS));
        assertFalse(ForgeweaveConfig.CLASSIC_OFF.contains(ForgeweaveConfig.MODIFIERS));
    }

    /**
     * The 36 materials that load with no other mod installed and that Tinkers' Construct 2 had. The
     * rest of the unconditional ones are in one of {@link MaterialFamily}'s two groups, below.
     */
    private static final Set<String> UPSTREAM_MATERIALS = Set.of(
            "ardite", "blaze", "blueslime", "bone", "cactus", "cobalt", "copper", "endrod", "endstone",
            "feather", "firewood", "flint", "ice", "iron", "knightslime", "leaf", "magmaslime", "manyullyn",
            "netherrack", "obsidian", "paper", "pig_iron", "prismarine", "reed", "slime", "slimeleaf_blue",
            "slimeleaf_orange", "slimeleaf_purple", "slimevine_blue", "slimevine_purple", "sponge", "steel",
            "stone", "string", "vine", "wood");

    private static final Set<String> MODERN = Set.of(
            "amethyst", "amethyst_bronze", "ancient", "bamboo", "basalt", "chorus", "diamond", "emerald", "hepatizon",
            "leather", "nahuatl", "necrotic_bone", "netherite", "phantom_membrane", "queens_slime", "rose_gold",
            "seared_stone", "slimewood", "wool");

    private static final Set<String> TRACK_B = Set.of(
            "fulmenite", "murkiron", "warspar", "duskspar", "nightshale", "hollowstone", "voidglass", "hardcinder",
            "voltcinder", "resonite", "starfall_stone",
            "ironbrand", "quakestone", "shardline", "embercast", "riftalloy", "tideiron", "cinderforge", "dreadalloy",
            "sunsteel", "hollowsteel", "truesteel", "stormalloy", "glowveil", "daybrass", "faultsteel", "skipalloy",
            "mendalloy", "mendstone",
            "atomic_matter_alloy");

    /**
     * Every material that loads without another mod is upstream's, or in exactly one of the two groups
     * classic turns off. A new one fails here until it is put on one side: add it to
     * {@link MaterialFamily}, or to {@link #UPSTREAM_MATERIALS} if Tinkers' Construct 2 had it.
     */
    @Test
    void everyUnconditionalMaterialIsUpstreamsOrInAGroupClassicTurnsOff() throws IOException {
        assertEquals(MODERN, Set.copyOf(MaterialFamily.MODERN.materials()));
        assertEquals(TRACK_B, Set.copyOf(MaterialFamily.TRACK_B.materials()));
        assertTrue(ForgeweaveConfig.CLASSIC_OFF.containsAll(
                Set.of(ForgeweaveConfig.MODERN_MATERIALS, ForgeweaveConfig.TRACK_B_MATERIALS)));

        Set<String> unconditional = new TreeSet<>();
        Path folder = projectRoot().resolve("src/main/resources/data/forgeweave/forgeweave/material");
        try (Stream<Path> files = Files.list(folder)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".json")).toList()) {
                if (!JsonParser.parseString(Files.readString(file)).getAsJsonObject().has("neoforge:conditions")) {
                    unconditional.add(file.getFileName().toString().replace(".json", ""));
                }
            }
        }
        Set<String> sorted = new TreeSet<>(UPSTREAM_MATERIALS);
        sorted.addAll(MODERN);
        sorted.addAll(TRACK_B);
        assertEquals(UPSTREAM_MATERIALS.size() + MODERN.size() + TRACK_B.size(), sorted.size(),
                "a material cannot be on two sides");
        assertEquals(sorted, unconditional, "sort every unconditional material into upstream's or a MaterialFamily");
    }

    private static Path projectRoot() {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            if (Files.exists(dir.resolve("settings.gradle"))) {
                return dir;
            }
        }
        throw new AssertionError("could not locate the project root");
    }

    @Test
    void classicOnDiskTurnsOffACompatConditionBeforeTheSpecLoads(@TempDir Path configDir) throws IOException {
        Path folder = configDir.resolve(ForgeweaveConfigMigration.FOLDER);
        Files.createDirectories(folder);
        Files.writeString(folder.resolve("compat-server.toml"), "[compat]\ncreateRecipes = true\n");
        assertTrue(ForgeweaveConfigCondition.readToggleFromDisk(configDir, "createRecipes"));

        Files.writeString(folder.resolve("general-server.toml"), "[general]\nclassic = true\n");
        assertFalse(ForgeweaveConfigCondition.readToggleFromDisk(configDir, "createRecipes"));
        List.of("immersiveEngineeringRecipes", "enderIoRecipes", "powahHeatSources",
                "elementariumMaterials", "mekanismModules")
                .forEach(toggle -> assertFalse(ForgeweaveConfigCondition.readToggleFromDisk(configDir, toggle), toggle));
    }

    /** The two material groups sit in content-server.toml, so the condition has to look there. */
    @Test
    void aMaterialGroupConditionReadsTheContentFile(@TempDir Path configDir) throws IOException {
        Path folder = configDir.resolve(ForgeweaveConfigMigration.FOLDER);
        Files.createDirectories(folder);
        assertTrue(ForgeweaveConfigCondition.readToggleFromDisk(configDir, "trackBMaterials"), "on by default");

        Files.writeString(folder.resolve("content-server.toml"), "[content]\ntrackBMaterials = false\n");
        assertFalse(ForgeweaveConfigCondition.readToggleFromDisk(configDir, "trackBMaterials"));
        assertTrue(ForgeweaveConfigCondition.readToggleFromDisk(configDir, "modernMaterials"));

        Files.writeString(folder.resolve("general-server.toml"), "[general]\nclassic = true\n");
        assertFalse(ForgeweaveConfigCondition.readToggleFromDisk(configDir, "modernMaterials"));
    }
}
