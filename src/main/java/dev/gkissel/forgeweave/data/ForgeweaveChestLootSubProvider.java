package dev.gkissel.forgeweave.data;

import net.minecraft.core.registries.Registries;
import net.minecraft.data.loot.LootTableSubProvider;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * Loot tables Forgeweave adds to vanilla chests through the {@code loot_modifiers/hard_spaghetti_in_*.json} global loot modifiers.
 * Today that is upstream 1.12's {@code GadgetEvents} pool: one roll, a 5% chance, of hard wheat
 * sticks.
 */
public class ForgeweaveChestLootSubProvider implements LootTableSubProvider {
    /** Upstream's {@code RandomChance(0.05f)}. */
    private static final float SPAGHETTI_CHANCE = 0.05f;

    public static final ResourceKey<LootTable> HARD_SPAGHETTI = ResourceKey.create(Registries.LOOT_TABLE,
            Identifier.fromNamespaceAndPath(Forgeweave.MODID, "chests/hard_spaghetti"));

    private final LootTableSubProvider.Context output;

    public ForgeweaveChestLootSubProvider(LootTableSubProvider.Context output) {
        this.output = output;
    }

    @Override
    public void run() {
        output.accept(HARD_SPAGHETTI, LootTable.lootTable().withPool(LootPool.lootPool()
                .setRolls(ContextIntProviders.exactly(1))
                .when(LootItemRandomChanceCondition.randomChance(SPAGHETTI_CHANCE))
                .add(LootItem.lootTableItem(ForgeweaveItems.HARD_SPAGHETTI.get()))));
    }
}
