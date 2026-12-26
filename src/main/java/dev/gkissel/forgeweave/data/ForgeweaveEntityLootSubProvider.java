package dev.gkissel.forgeweave.data;

import java.util.stream.Stream;

import net.minecraft.advancements.predicates.entity.EntityPredicate;
import net.minecraft.advancements.predicates.MinMaxBounds;
import net.minecraft.advancements.predicates.entity.CubeMobPredicate;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.EnchantedCountIncreaseFunction;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemEntityPropertyCondition;
import net.minecraft.world.level.storage.loot.providers.number.floats.ContextFloatProviders;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;

import net.minecraft.data.loot.EntityLootSubProvider;
import net.minecraft.data.loot.LootTableSubProvider;

import dev.gkissel.forgeweave.block.SlimeColour;
import dev.gkissel.forgeweave.entity.ForgeweaveEntities;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * Loot for Forgeweave's own mobs. Only the blue slime has any (issue #451, parity audit T20); the
 * shuriken and the dropped-tool entity are {@code MobCategory.MISC} and so are not loot-bearing at
 * all, which is why {@link #getKnownEntityTypes} lists the blue slime alone -- the base provider
 * otherwise demands a table for every entity in the game.
 */
public class ForgeweaveEntityLootSubProvider extends EntityLootSubProvider {
    protected ForgeweaveEntityLootSubProvider(LootTableSubProvider.Context output) {
        super(FeatureFlags.REGISTRY.allFlags(), output);
    }

    /**
     * Upstream 1.12's {@code assets/tconstruct/loot_tables/entities/blueslime.json}: one pool, one
     * entry, {@code set_count} 0-2 and a 0-1 looting bonus -- gated (upstream:
     * {@code EntityBlueSlime#getLootTable} returning {@code LootTableList.EMPTY} above size 1) to
     * the smallest slime only, which on 1.21 is the same {@code slime}/{@code size} entity condition
     * vanilla's own slime table states the rule with.
     *
     * <p>The entry is the <em>blue</em> slime ball ({@code tconstruct:edible} metadata 1 upstream,
     * {@code matSlimeBallBlue}). #451 stood the vanilla green ball in before the coloured balls
     * existed; #635 shipped them and #731 swapped the table over.
     *
     * <p>Vanilla's second entry -- one guaranteed slime ball when a frog is the killer -- is vanilla's
     * own frog-eats-slime feature, not upstream's, and a frog cannot eat a blue slime (its
     * {@code frog_food} entity tag names {@code minecraft:slime} and {@code minecraft:magma_cube}
     * only), so it is deliberately absent rather than dropped.
     */
    @Override
    public void generate() {
        add(ForgeweaveEntities.BLUE_SLIME.get(), LootTable.lootTable()
                .withPool(LootPool.lootPool()
                        .add(LootItem.lootTableItem(ForgeweaveItems.slimeBallItem(SlimeColour.BLUE).get())
                                .apply(SetItemCountFunction.setCount(ContextIntProviders.between(0, 2)))
                                .apply(EnchantedCountIncreaseFunction.lootingMultiplier(this.enchantments,
                                        ContextFloatProviders.between(0.0F, 1.0F))))
                        .when(LootItemEntityPropertyCondition.hasProperties(LootContext.EntityTarget.THIS,
                                EntityPredicate.Builder.entity()
                                        .cubeMob(CubeMobPredicate.sized(MinMaxBounds.Ints.exactly(1)))))));
    }

    @Override
    protected Stream<Holder.Reference<EntityType<?>>> getKnownEntityTypes() {
        return super.getKnownEntityTypes().filter(type -> type.is(ForgeweaveEntities.BLUE_SLIME.key()));
    }
}
