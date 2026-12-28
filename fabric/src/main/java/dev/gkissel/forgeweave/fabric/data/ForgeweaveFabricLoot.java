package dev.gkissel.forgeweave.fabric.data;

import java.util.Map;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.NestedLootTable;

import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.fabricmc.loader.api.FabricLoader;

/**
 * The loot tables we add to other tables, which the NeoForge build does with the {@code neoforge:add_table}
 * files in {@code data/forgeweave/loot_modifiers}. {@code ForgeweaveFabricLootTest} keeps the two lists the
 * same. Like those files, this applies whichever pack the table comes from.
 */
public final class ForgeweaveFabricLoot {
    /** The table added to, and the table of ours that joins it as a pool rolled once. */
    static final Map<ResourceKey<LootTable>, ResourceKey<LootTable>> ADDED = Map.of(
            table("minecraft:chests/desert_pyramid"), table("forgeweave:chests/hard_spaghetti"),
            table("minecraft:chests/jungle_temple"), table("forgeweave:chests/hard_spaghetti"),
            table("minecraft:chests/stronghold_crossing"), table("forgeweave:chests/hard_spaghetti"),
            table("minecraft:entities/wither_skeleton"), table("forgeweave:inject/wither_skeleton"));

    private ForgeweaveFabricLoot() {}

    public static void register() {
        if (FabricLoader.getInstance().getModContainer("forgeweave").orElseThrow().findPath("data/forgeweave").isEmpty()) {
            return; // a build without fabric_ship_data (gradle.properties) has no tables to add
        }
        LootTableEvents.MODIFY.register((key, table, source, registries) -> {
            ResourceKey<LootTable> added = ADDED.get(key);
            if (added != null) {
                table.withPool(LootPool.lootPool().add(NestedLootTable.lootTableReference(
                        registries.lookupOrThrow(Registries.LOOT_TABLE).getOrThrow(added))));
            }
        });
    }

    private static ResourceKey<LootTable> table(String id) {
        return ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse(id));
    }
}
