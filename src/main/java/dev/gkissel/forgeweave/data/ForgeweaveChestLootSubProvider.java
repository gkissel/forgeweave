package dev.gkissel.forgeweave.data;

import java.util.function.BiConsumer;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.loot.LootTableSubProvider;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * Loot tables Forgeweave adds to vanilla chests through {@link ForgeweaveLootModifierProvider}.
 * Today that is upstream 1.12's {@code GadgetEvents} pool: one roll, a 5% chance, of hard wheat
 * sticks.
 */
public class ForgeweaveChestLootSubProvider implements LootTableSubProvider {
    /** Upstream's {@code RandomChance(0.05f)}. */
    private static final float SPAGHETTI_CHANCE = 0.05f;

    public static final ResourceKey<LootTable> HARD_SPAGHETTI = ResourceKey.create(Registries.LOOT_TABLE,
            ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "chests/hard_spaghetti"));

    public ForgeweaveChestLootSubProvider(HolderLookup.Provider registries) {}

    @Override
    public void generate(BiConsumer<ResourceKey<LootTable>, LootTable.Builder> output) {
        output.accept(HARD_SPAGHETTI, LootTable.lootTable().withPool(LootPool.lootPool()
                .setRolls(ConstantValue.exactly(1.0F))
                .when(LootItemRandomChanceCondition.randomChance(SPAGHETTI_CHANCE))
                .add(LootItem.lootTableItem(ForgeweaveItems.HARD_SPAGHETTI.get()))));
    }
}
