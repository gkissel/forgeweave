package dev.gkissel.forgeweave.fabric.data;

import java.util.Map;

import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.NestedLootTable;

import dev.gkissel.forgeweave.Forgeweave;

/** Our loot in vanilla's tables. The chances are in our own tables. */
public final class ForgeweaveFabricLoot {
    private static final ResourceKey<LootTable> HARD_SPAGHETTI = table(Forgeweave.MODID, "chests/hard_spaghetti");

    /** Vanilla's table, and the one of ours that is rolled with it. */
    static final Map<ResourceKey<LootTable>, ResourceKey<LootTable>> ADDED = Map.of(
            table("minecraft", "chests/desert_pyramid"), HARD_SPAGHETTI,
            table("minecraft", "chests/jungle_temple"), HARD_SPAGHETTI,
            table("minecraft", "chests/stronghold_crossing"), HARD_SPAGHETTI,
            table("minecraft", "entities/wither_skeleton"), table(Forgeweave.MODID, "inject/wither_skeleton"));

    /** Called once at startup. */
    public static void register() {
        LootTableEvents.MODIFY.register((key, table, source, registries) -> {
            ResourceKey<LootTable> ours = ADDED.get(key);
            if (ours != null) {
                // A pool rolls once unless told otherwise, and this one has nothing else to pick.
                table.withPool(LootPool.lootPool().add(NestedLootTable.lootTableReference(registries.getOrThrow(ours))));
            }
        });
    }

    private static ResourceKey<LootTable> table(String namespace, String path) {
        return ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(namespace, path));
    }

    private ForgeweaveFabricLoot() {}
}
