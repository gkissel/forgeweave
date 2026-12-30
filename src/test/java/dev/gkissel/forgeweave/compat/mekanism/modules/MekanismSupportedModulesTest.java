package dev.gkissel.forgeweave.compat.mekanism.modules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;

import dev.gkissel.forgeweave.item.ArmorPieceItem;

/**
 * Playtest 1.0.0 line 8, with Mekanism loaded: 34 "imcMethod already registered" errors, one per
 * Forgeweave gear item, and an item without a registration of its own got no modules at all. Mekanism
 * 10.8 reads the modules an item takes from the {@code mekanism:supported_modules} data map instead of
 * from messages, so the same promise is now one row per Forgeweave item in the generated file.
 */
class MekanismSupportedModulesTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static JsonObject rows() throws IOException {
        Path dir = Path.of("").toAbsolutePath();
        while (!Files.exists(dir.resolve("settings.gradle"))) {
            dir = dir.getParent();
        }
        return JsonParser.parseString(Files.readString(dir.resolve(
                "src/generated/resources/datapacks/mekanism/data/mekanism/data_maps/item/supported_modules.json")))
                .getAsJsonObject().getAsJsonObject("values");
    }

    @Test
    void everyGearItemHasModulesOfItsOwnAndNothingElseIsTouched() throws IOException {
        List<Item> gear = MekanismModuleContainer.gearItems();
        assertEquals(39, gear.size(),
                "non-vacuity: the 34 the 1.0.0 log counted, plus the shield, halberd, spear and glaive (#1261)"
                        + " and the trident (#1326)");

        JsonObject rows = rows();
        Set<String> ids = gear.stream().map(item -> BuiltInRegistries.ITEM.getKey(item).toString())
                .collect(Collectors.toSet());
        assertEquals(ids, rows.keySet(), "one row per Forgeweave item, and none on Mekanism's own gear or tags");

        for (Item item : gear) {
            Set<String> modules = new HashSet<>();
            for (JsonElement module : rows.getAsJsonArray(BuiltInRegistries.ITEM.getKey(item).toString())) {
                String id = module.getAsString();
                assertTrue(modules.add(id), item + " lists " + id + " twice");
                assertTrue(id.startsWith("mekanism:")
                        && MekanismGearModules.WIRING_BY_ID.containsKey(id.substring("mekanism:".length())),
                        item + " lists " + id + ", which is not a module Mekanism has");
            }
            boolean armor = item instanceof ArmorPieceItem;
            assertTrue(modules.contains("mekanism:energy_unit"), item + " takes no energy unit");
            assertEquals(armor, modules.contains("mekanism:radiation_shielding_unit"), item + " " + modules);
            assertEquals(!armor, modules.contains("mekanism:excavation_escalation_unit"), item + " " + modules);
            assertFalse(modules.size() < 8, item + " only takes " + modules);
        }
    }

    /** Every module is offered by at least one item, or the row that wires it can never do anything. */
    @Test
    void everyModuleOfMekanismsFitsSomePiece() throws IOException {
        Set<String> offered = new HashSet<>();
        rows().asMap().values().forEach(modules -> modules.getAsJsonArray()
                .forEach(module -> offered.add(module.getAsString().substring("mekanism:".length()))));
        assertEquals(MekanismGearModules.WIRING_BY_ID.keySet(), offered);
    }
}
