package dev.gkissel.forgeweave.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/**
 * The price list in {@link MeltingForms}. {@code MeltingFormsGameTests} covers the lookup, which needs
 * bound tags and the mod's own fluids.
 */
class MeltingFormsTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /**
     * The cheapest way each surveyed mod makes each form, read from the recipes in its 1.21.1 jar:
     * {@code ingots} in, {@code made} out. Melting what came out may not give more than went in. The
     * same form costs different amounts in different mods, which is why the price depends on the mod.
     */
    @ParameterizedTest(name = "{0} {1}: {2} ingots make {3}")
    @CsvSource({
        "create,                  c:plates/iron,             1,   1",
        "immersiveengineering,    c:plates/iron,             1,   1",
        "eternalores,             c:plates/iron,             1,   1",
        "alltheores,              c:gears/iron,              4,   1",
        "immersiveengineering,    c:gears/iron,              4,   1",
        "industrialforegoing,     c:gears/iron,              4,   1",
        "pneumaticcraft,          c:gears/iron,              4,   1",
        "railcraft,               c:gears/iron,              4,   1",
        "enderio,                 c:gears/iron,              4,   1",
        "modern_industrialization, c:gears/iron,             4,   2",
        "energizedpower,          c:gears/iron,              2,   1",
        "eternalores,             c:gears/iron,              1,   1",
        "mifa,                    c:gears/netherite,         1,   1",
        "immersiveengineering,    c:rods/iron,               1,   2",
        "createaddition,          c:rods/iron,               1,   2",
        "eternalores,             c:rods/iron,               1,   2",
        "modern_industrialization, c:rods/iron,              1,   2",
        "tfmg,                    c:rods/steel,              1,   4",
        "immersiveengineering,    c:wires/copper,            1,   2",
        "createaddition,          c:wires/copper,            1,   2",
        "energizedpower,          c:wires/copper,            1,   3",
        "eternalores,             c:foils/iron,              1,   2",
        "immersiveengineering,    c:sheetmetals/iron,        4,   4",
        "createdeco,              createdeco:copper_sheet_metal, 4, 4",
        "eternalores,             c:small_dusts/iron,        1,   9",
        "oritech,                 c:small_dusts/iron,        1,   9",
        "modern_industrialization, c:tiny_dusts/iron,        1,   9",
        "ftbmaterials,            c:tiny_dusts/iron,         1,   9",
        "eternalores,             c:dust_blocks/iron,        9,   1",
        "eternalores,             c:small_clumps/iron,       1,   9",
        "eternalores,             c:enriched/iron,           1,   1",
        "eternalores,             c:enriched_blocks/iron,    9,   1",
        "eternalores,             c:gem_shards/amethyst,     1,   9",
        "geore,                   geore:geore_blocks/iron,   4,   1",
        // Mekanism 10.8's own tags. Each step back down its ore chain is one to one.
        "mekanism,                mekanism:clumps/tin,       1,   1",
        "mekanism,                mekanism:shards/tin,       1,   1",
        "mekanism,                mekanism:crystals/tin,     1,   1",
        "mekanism,                mekanism:dirty_dusts/tin,  1,   1",
        "createsifter,            createsifter:raw_iron_piece, 1, 4",
        "modern_industrialization, modern_industrialization:iron_bolt, 1, 4",
        "modern_industrialization, modern_industrialization:iron_ring, 1, 2",
        "modern_industrialization, modern_industrialization:copper_wire, 1, 2",
        "modern_industrialization, modern_industrialization:copper_fine_wire, 1, 8",
        "modern_industrialization, modern_industrialization:iron_double_ingot, 2, 1",
        "modern_industrialization, modern_industrialization:iron_large_plate, 4, 1",
        "modern_industrialization, modern_industrialization:iron_curved_plate, 1, 1",
        // Two curved plates and a rod make four.
        "modern_industrialization, modern_industrialization:iron_blade, 5, 8",
        // Forgeweave's own. A plate takes two ingots by hand and one in a press.
        "forgeweave,              c:plates/steel,            1,   1",
        "forgeweave,              c:double_plates/steel,     4,   1",
        "forgeweave,              c:gears/steel,             4,   1",
        "forgeweave,              c:rods/steel,              2,   2",
        "forgeweave,              c:small_dusts/steel,       1,   3",
        "forgeweave,              c:tiny_dusts/steel,        1,   9",
        "forgeweave,              c:wires/steel,             1,   3",
    })
    void meltingWhatAnIngotMadeNeverGivesMoreThanTheIngot(String mod, String form, int ingots, int made) {
        for (int unit : new int[] {144, 100, 666}) {
            int back = MeltingForms.priceOf(mod, form, unit).orElseThrow(() -> new AssertionError("no price for " + form)) * made;
            assertTrue(back <= ingots * unit, form + " from " + mod + " returns " + back + " of " + ingots * unit);
            // Nor does it lose more than the rounding: the price is the cost, not a fee.
            assertTrue(back > ingots * unit - made, form + " from " + mod + " returns only " + back + " of " + ingots * unit);
        }
    }

    /** Umbrella tags and things made of no metal name no form. A {@code %s} never matches an empty name. */
    @Test
    void tagsThatNameNoMetalHaveNoPrice() {
        for (String tag : new String[] {"c:dusts", "c:ores", "c:plates", "c:rods/", "c:gears",
                "c:ores_in_ground/stone", "c:tools/iron", "c:foods/iron", "minecraft:iron_ores", "forge:plates/iron"}) {
            assertEquals(Optional.empty(), MeltingForms.priceOf("minecraft", tag, 144), tag);
        }
    }
}
