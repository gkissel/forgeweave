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

import net.neoforged.neoforge.common.ModConfigSpec;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
            // content: families upstream had, and a behaviour option rather than a family
            "HARVEST_TOOLS", "MELEE_WEAPONS", "RANGED_WEAPONS", "GADGETS", "SMELTERY", "MODIFIERS",
            "RETURN_EXCHANGED_PARTS",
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

    /** The Worktable and borderless glass go; Embossing is in 1.12, so the toggle that gates it stays. */
    @Test
    void theWorktableAndBorderlessGlassGoButEmbossingStays() {
        assertTrue(ForgeweaveConfig.CLASSIC_OFF.contains(ForgeweaveConfig.MODIFIER_WORKTABLE));
        assertTrue(ForgeweaveConfig.CLASSIC_OFF.contains(ForgeweaveConfig.BORDERLESS_GLASS));
        assertFalse(ForgeweaveConfig.CLASSIC_OFF.contains(ForgeweaveConfig.MODIFIERS));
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
}
