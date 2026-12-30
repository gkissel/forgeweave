package dev.gkissel.forgeweave.data;

import java.util.concurrent.CompletableFuture;

import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.predicates.LootItemEntityPropertyCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

import net.neoforged.neoforge.common.data.GlobalLootModifierProvider;
import net.neoforged.neoforge.common.loot.AddTableLootModifier;
import net.neoforged.neoforge.common.loot.LootTableIdCondition;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.modifier.VitalHearts;

/**
 * Global loot modifiers, NeoForge's stand-in for upstream's {@code LootTableLoadEvent} pools.
 * Upstream 1.12's {@code GadgetEvents} adds its hard-spaghetti pool to the desert pyramid,
 * stronghold crossing and jungle temple chests; each gets one {@code neoforge:add_table} here that
 * rolls {@link ForgeweaveChestLootSubProvider#HARD_SPAGHETTI}.
 */
public class ForgeweaveLootModifierProvider extends GlobalLootModifierProvider {
    public ForgeweaveLootModifierProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries, Forgeweave.MODID);
    }

    @Override
    protected void start() {
        // #429: wither skeletons also roll forgeweave:inject/wither_skeleton (the necrotic bone).
        // Hand-written JSON until this provider existed; same shape, now generated.
        add("necrotic_bone", new AddTableLootModifier(new LootItemCondition[] {
                LootTableIdCondition.builder(ResourceLocation.withDefaultNamespace("entities/wither_skeleton")).build()},
                ResourceKey.create(Registries.LOOT_TABLE,
                        ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "inject/wither_skeleton"))));
        // #1500: the roll itself, chance included, is in the table.
        for (VitalHearts heart : VitalHearts.values()) {
            add(heart.getSerializedName(), new AddTableLootModifier(new LootItemCondition[] {
                    LootItemEntityPropertyCondition.hasProperties(LootContext.EntityTarget.THIS,
                            EntityPredicate.Builder.entity().of(heart.droppedBy())).build()}, heart.lootTable()));
        }
        spaghetti("desert_pyramid", BuiltInLootTables.DESERT_PYRAMID);
        spaghetti("stronghold_crossing", BuiltInLootTables.STRONGHOLD_CROSSING);
        spaghetti("jungle_temple", BuiltInLootTables.JUNGLE_TEMPLE);
    }

    private void spaghetti(String name, ResourceKey<LootTable> chest) {
        add("hard_spaghetti_in_" + name, new AddTableLootModifier(new LootItemCondition[] {
                LootTableIdCondition.builder(chest.location()).build()}, ForgeweaveChestLootSubProvider.HARD_SPAGHETTI));
    }
}
