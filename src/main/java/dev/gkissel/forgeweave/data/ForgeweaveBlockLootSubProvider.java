package dev.gkissel.forgeweave.data;

import java.util.Arrays;
import java.util.Set;

import net.minecraft.advancements.critereon.StatePropertiesPredicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.data.loot.BlockLootSubProvider;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.CopyBlockState;
import net.minecraft.world.level.storage.loot.functions.CopyComponentsFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.AnyOfCondition;
import net.minecraft.world.level.storage.loot.predicates.BonusLevelTableCondition;
import net.minecraft.world.level.storage.loot.predicates.InvertedLootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemBlockStatePropertyCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;

import dev.gkissel.forgeweave.api.modifier.Modifier;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedLook;
import dev.gkissel.forgeweave.block.SearedTier;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.trackb.TrackBAlloy;
import dev.gkissel.forgeweave.trackb.TrackBOre;

/**
 * The Part Builder and Tool Station drop themselves, keeping their inventory contents dropped
 * separately on removal. They also copy their {@link ForgeweaveDataComponents#TEXTURE} component
 * from the block entity onto the dropped item (issue #43: breaking a spruce-textured table should
 * still drop a spruce-textured table item, not reset to the default), the same
 * {@code minecraft:copy_components} mechanism vanilla uses for nameable-block-entity drops -- the
 * block entities' {@code collectImplicitComponents} overrides expose the stored wood as that
 * component so this loot function can find it via {@code LootContextParams.BLOCK_ENTITY}.
 */
public class ForgeweaveBlockLootSubProvider extends BlockLootSubProvider {
    public ForgeweaveBlockLootSubProvider(HolderLookup.Provider registries) {
        super(Set.of(), FeatureFlags.REGISTRY.allFlags(), registries);
    }

    /**
     * Upstream's slime leaves are {@code IShearable} and override {@code getSilkTouchDrop}, so either
     * tool takes the block itself; broken by anything else they roll their sapling instead
     * ({@code getItemDropped} plus {@code getSaplingDropChance} of 25, issue #488, parity audit T57).
     *
     * <p>The four chances are upstream's own fortune curve read off 1.12's {@code BlockLeaves
     * #harvestBlock}: a base one-in-25, then {@code chance -= 2 << fortune} clamped at 10, so
     * 1/25, 1/21, 1/17 and 1/10. Vanilla's {@code createLeavesDrops} would be the one-liner here but
     * it also drops sticks, which slime leaves -- hanging off a congealed-slime trunk, not wood --
     * never do upstream.
     */
    private LootTable.Builder slimeLeavesDrop(Block block, Block sapling) {
        HolderLookup.RegistryLookup<Enchantment> enchantments = registries.lookupOrThrow(Registries.ENCHANTMENT);
        return createSilkTouchOrShearsDispatchTable(block,
                applyExplosionCondition(block, LootItem.lootTableItem(sapling))
                        .when(BonusLevelTableCondition.bonusLevelFlatChance(
                                enchantments.getOrThrow(Enchantments.FORTUNE),
                                1F / 25F, 1F / 21F, 1F / 17F, 1F / 10F)));
    }

    @Override
    protected void generate() {
        add(ForgeweaveBlocks.PART_BUILDER.get(), retexturedTableDrop(ForgeweaveBlocks.PART_BUILDER.get()));
        add(ForgeweaveBlocks.TOOL_STATION.get(), retexturedTableDrop(ForgeweaveBlocks.TOOL_STATION.get()));
        add(ForgeweaveBlocks.TOOL_FORGE.get(), retexturedTableDrop(ForgeweaveBlocks.TOOL_FORGE.get()));
        add(ForgeweaveBlocks.CRAFTING_STATION.get(), retexturedTableDrop(ForgeweaveBlocks.CRAFTING_STATION.get()));
        add(ForgeweaveBlocks.STENCIL_TABLE.get(), retexturedTableDrop(ForgeweaveBlocks.STENCIL_TABLE.get()));
        // The Drying Rack keeps the slab it was crafted from, like the tables; its item spills.
        add(ForgeweaveBlocks.DRYING_RACK.get(), retexturedTableDrop(ForgeweaveBlocks.DRYING_RACK.get()));
        // #1057: the Modifier Worktable carries no TEXTURE component, so it drops plainly.
        dropSelf(ForgeweaveBlocks.MODIFIER_WORKTABLE.get());
        // The small gadgets drop themselves; the stone wall torch drops like the stone torch
        // (dropsLike in ForgeweaveBlocks), as vanilla's wall torch does.
        dropSelf(ForgeweaveBlocks.STONE_TORCH.get());
        dropSelf(ForgeweaveBlocks.STONE_LADDER.get());
        dropSelf(ForgeweaveBlocks.WOODEN_RAIL.get());
        dropSelf(ForgeweaveBlocks.PUNJI_STICKS.get());
        ForgeweaveBlocks.slimeChannels().values().forEach(channel -> dropSelf(channel.get()));

        // The Pattern Chest and Part Chest (issue #66) carry no TEXTURE component, but since issue
        // #478 (parity audit T47) they carry their contents: upstream's chestsKeepInventory, as the
        // vanilla minecraft:container component ChestBlockEntity#collectImplicitComponents exposes.
        add(ForgeweaveBlocks.PATTERN_CHEST.get(), chestDrop(ForgeweaveBlocks.PATTERN_CHEST.get()));
        add(ForgeweaveBlocks.PART_CHEST.get(), chestDrop(ForgeweaveBlocks.PART_CHEST.get()));

        // The Wooden Hopper (docs/SCOPE.md M5, issue #822): matches vanilla's own hopper loot table
        // exactly (createNameableBlockEntityTable copies only a custom name, never the contents --
        // unlike the chests above, a broken hopper spills its items instead of keeping them).
        add(ForgeweaveBlocks.WOODEN_HOPPER.get(), this::createNameableBlockEntityTable);

        // Grout (docs/SCOPE.md M2 issue #93; issue #129): drops itself, matching upstream's BlockSoil
        // (no getDrops override for the GROUT type).
        dropSelf(ForgeweaveBlocks.GROUT.get());

        // #339 -- the slimy muds, same BlockSoil self-drop as grout.
        dropSelf(ForgeweaveBlocks.SLIMY_MUD_GREEN.get());
        dropSelf(ForgeweaveBlocks.SLIMY_MUD_MAGMA.get());
        dropSelf(ForgeweaveBlocks.SLIMY_MUD_BLUE.get()); // #635 (parity audit T57)

        // #429 -- graveyard and consecrated soil, same BlockSoil self-drop.
        dropSelf(ForgeweaveBlocks.GRAVEYARD_SOIL.get());
        dropSelf(ForgeweaveBlocks.CONSECRATED_SOIL.get());
        dropSelf(ForgeweaveBlocks.MUD_BRICK_BLOCK.get()); // #502 (T71)

        // #449 (parity audit T18) -- the slime island's blocks. Dirt and congealed slime drop
        // themselves; slime grass drops its own dirt, upstream's BlockSlimeGrass#getItemDropped
        // (a silk-touch pick still yields the grass, which createSingleItemTable's silk-touch
        // sibling below gives for free). Leaves and plants drop only to shears or silk touch,
        // upstream's IShearable plus a getItemDropped of null -- their other upstream drops
        // (saplings from leaves, coloured slime balls from the canopy) wait on the sapling and
        // slime-ball tickets (parity audit T57).
        for (ForgeweaveBlocks.SlimeSoil soil : ForgeweaveBlocks.slimeSoils()) {
            dropSelf(soil.dirt().get());
            add(soil.grass().get(), block -> createSingleItemTableWithSilkTouch(block, soil.dirt().get()));
        }
        // Every congealed and coloured slime block drops itself, upstream's own behaviour --
        // neither BlockSlimeCongealed nor BlockSlime overrides its drop (#449/#450/#625/#635).
        for (ForgeweaveBlocks.SlimeFamily family : ForgeweaveBlocks.slimeFamilies()) {
            dropSelf(family.congealed().get());
            if (family.slimeBlock() != null) {
                dropSelf(family.slimeBlock().get());
            }
        }
        for (ForgeweaveBlocks.SlimePlants plants : ForgeweaveBlocks.slimePlants()) {
            add(plants.leaves().get(), block -> slimeLeavesDrop(block, plants.sapling().get()));
            add(plants.tallGrass().get(), block -> createShearsOnlyDrop(block));
            add(plants.fern().get(), block -> createShearsOnlyDrop(block));
            dropSelf(plants.sapling().get()); // #488 (T57)
            plants.vines().forEach(vine -> add(vine.get(), block -> createShearsOnlyDrop(block))); // #488 (T57)
        }

        // The seared brick block family (docs/SCOPE.md M2 issue #93): plain decorative blocks, no
        // tool-tier gating (ForgeweaveBlocks javadoc), so every variant just drops itself -- matching
        // upstream 1.12's own BlockSeared, which never overrides loot ("Safe for decoration").
        searedDrop(ForgeweaveBlocks.SEARED_STONE.get());
        searedDrop(ForgeweaveBlocks.SEARED_COBBLESTONE.get());
        searedDrop(ForgeweaveBlocks.SEARED_PAVER.get());
        searedDrop(ForgeweaveBlocks.SEARED_BRICKS.get());
        searedDrop(ForgeweaveBlocks.SEARED_CRACKED_BRICKS.get());
        searedDrop(ForgeweaveBlocks.SEARED_FANCY_BRICKS.get());
        searedDrop(ForgeweaveBlocks.SEARED_SQUARE_BRICKS.get());
        searedDrop(ForgeweaveBlocks.SEARED_TRIANGLE_BRICKS.get());
        searedDrop(ForgeweaveBlocks.SEARED_SMALL_BRICKS.get());
        searedDrop(ForgeweaveBlocks.SEARED_ROAD.get());
        searedDrop(ForgeweaveBlocks.SEARED_TILE.get());
        searedDrop(ForgeweaveBlocks.SEARED_CREEPER.get());
        ForgeweaveBlocks.DECORATIVE_SEARED.forEach(block -> searedDrop(block.get())); // #1476

        // Seared stairs + slabs (docs/SCOPE.md M3.4-5 issue #274): stairs always drop themselves
        // (upstream's BlockSearedStairs overrides no loot either); slabs use vanilla's own
        // createSlabItemTable, which drops 2 from the double-slab state, matching every vanilla slab.
        dropSelf(ForgeweaveBlocks.SEARED_STAIRS_STONE.get());
        dropSelf(ForgeweaveBlocks.SEARED_STAIRS_COBBLESTONE.get());
        dropSelf(ForgeweaveBlocks.SEARED_STAIRS_PAVER.get());
        dropSelf(ForgeweaveBlocks.SEARED_STAIRS_BRICKS.get());
        dropSelf(ForgeweaveBlocks.SEARED_STAIRS_CRACKED_BRICKS.get());
        dropSelf(ForgeweaveBlocks.SEARED_STAIRS_FANCY_BRICKS.get());
        dropSelf(ForgeweaveBlocks.SEARED_STAIRS_SQUARE_BRICKS.get());
        dropSelf(ForgeweaveBlocks.SEARED_STAIRS_TRIANGLE_BRICKS.get());
        dropSelf(ForgeweaveBlocks.SEARED_STAIRS_SMALL_BRICKS.get());
        dropSelf(ForgeweaveBlocks.SEARED_STAIRS_ROAD.get());
        dropSelf(ForgeweaveBlocks.SEARED_STAIRS_TILE.get());
        dropSelf(ForgeweaveBlocks.SEARED_STAIRS_CREEPER.get());

        add(ForgeweaveBlocks.SEARED_SLAB_STONE.get(), createSlabItemTable(ForgeweaveBlocks.SEARED_SLAB_STONE.get()));
        add(ForgeweaveBlocks.SEARED_SLAB_COBBLESTONE.get(), createSlabItemTable(ForgeweaveBlocks.SEARED_SLAB_COBBLESTONE.get()));
        add(ForgeweaveBlocks.SEARED_SLAB_PAVER.get(), createSlabItemTable(ForgeweaveBlocks.SEARED_SLAB_PAVER.get()));
        add(ForgeweaveBlocks.SEARED_SLAB_BRICKS.get(), createSlabItemTable(ForgeweaveBlocks.SEARED_SLAB_BRICKS.get()));
        add(ForgeweaveBlocks.SEARED_SLAB_CRACKED_BRICKS.get(), createSlabItemTable(ForgeweaveBlocks.SEARED_SLAB_CRACKED_BRICKS.get()));
        add(ForgeweaveBlocks.SEARED_SLAB_FANCY_BRICKS.get(), createSlabItemTable(ForgeweaveBlocks.SEARED_SLAB_FANCY_BRICKS.get()));
        add(ForgeweaveBlocks.SEARED_SLAB_SQUARE_BRICKS.get(), createSlabItemTable(ForgeweaveBlocks.SEARED_SLAB_SQUARE_BRICKS.get()));
        add(ForgeweaveBlocks.SEARED_SLAB_TRIANGLE_BRICKS.get(), createSlabItemTable(ForgeweaveBlocks.SEARED_SLAB_TRIANGLE_BRICKS.get()));
        add(ForgeweaveBlocks.SEARED_SLAB_SMALL_BRICKS.get(), createSlabItemTable(ForgeweaveBlocks.SEARED_SLAB_SMALL_BRICKS.get()));
        add(ForgeweaveBlocks.SEARED_SLAB_ROAD.get(), createSlabItemTable(ForgeweaveBlocks.SEARED_SLAB_ROAD.get()));
        add(ForgeweaveBlocks.SEARED_SLAB_TILE.get(), createSlabItemTable(ForgeweaveBlocks.SEARED_SLAB_TILE.get()));
        add(ForgeweaveBlocks.SEARED_SLAB_CREEPER.get(), createSlabItemTable(ForgeweaveBlocks.SEARED_SLAB_CREEPER.get()));

        // Brownstone: upstream's BlockBrownstone and its slabs and stairs override no loot, so each
        // drops itself, and a double slab drops 2 like every vanilla slab.
        for (ForgeweaveBlocks.Brownstone brownstone : ForgeweaveBlocks.BROWNSTONE) {
            dropSelf(brownstone.block().get());
            dropSelf(brownstone.stairs().get());
            add(brownstone.slab().get(), createSlabItemTable(brownstone.slab().get()));
        }

        // The smeltery multiblock (docs/SCOPE.md M2 issue #95). The cores and the drain carry no
        // component worth keeping, but a broken tank keeps whatever fluid it held -- upstream 1.12's
        // BlockTank#getDrops writes the same thing onto the dropped stack (NOTICE.md).
        dropSelf(ForgeweaveBlocks.STANDARD_CORE.get());
        dropSelf(ForgeweaveBlocks.NETHER_CORE.get());
        dropSelf(ForgeweaveBlocks.END_CORE.get()); // #845
        dropSelf(ForgeweaveBlocks.DEEP_CORE.get()); // #845
        dropSelf(ForgeweaveBlocks.SEARED_FURNACE_CONTROLLER.get()); // #442
        dropSelf(ForgeweaveBlocks.SEARED_RESERVOIR_CONTROLLER.get()); // T44/#475
        searedDrop(ForgeweaveBlocks.SEARED_DRAIN.get());
        // #972 -- the energized tank. Its fuel sample and energy buffer stay in the world rather
        // than riding the dropped stack: a sample is one bucket of a fluid a player can pour back in,
        // and a buffer that survived being mined would be a free battery. Plain dropSelf, like the
        // drain, rather than the tank family's tankDrop.
        dropSelf(ForgeweaveBlocks.ENERGIZED_TANK.get());
        // #277 -- the duct's filter item is dropped by SearedDuctBlock#onRemove, not by this table.
        searedDrop(ForgeweaveBlocks.SEARED_DUCT.get());
        searedDrop(ForgeweaveBlocks.SEARED_CHUTE.get());
        // #986 -- the fluid stays with the block; CasterBlock#onRemove spills the items.
        add(ForgeweaveBlocks.SEARED_CASTER.get(),
                tankDrop(ForgeweaveBlocks.SEARED_CASTER.get(), ForgeweaveDataComponents.FLUID_CONTENTS.get()));
        add(ForgeweaveBlocks.ALLOY_CASTER.get(),
                tankDrop(ForgeweaveBlocks.ALLOY_CASTER.get(), ForgeweaveDataComponents.FLUID_CONTENTS.get()));
        dropSelf(ForgeweaveBlocks.CASTER_HUB.get());
        dropSelf(ForgeweaveBlocks.SEARED_CHANNEL.get()); // #441, parity audit T9
        add(ForgeweaveBlocks.SEARED_TANK.get(), tankDrop(ForgeweaveBlocks.SEARED_TANK.get()));
        add(ForgeweaveBlocks.SEARED_GAUGE.get(), tankDrop(ForgeweaveBlocks.SEARED_GAUGE.get()));
        add(ForgeweaveBlocks.SEARED_WINDOW.get(), tankDrop(ForgeweaveBlocks.SEARED_WINDOW.get()));

        // Plain seared glass (docs/SCOPE.md M3.3 issue #289): no BlockEntity/held state, plain self-drop.
        searedDrop(ForgeweaveBlocks.SEARED_GLASS.get());

        // #100 -- casting (docs/SCOPE.md M2 issue #100). Held items and any in-flight fluid are
        // dropped by the block entity itself (CastingBlock#onRemove, FaucetBlockEntity), so the
        // blocks themselves just drop as blocks.
        dropSelf(ForgeweaveBlocks.CASTING_TABLE.get());
        dropSelf(ForgeweaveBlocks.CASTING_BASIN.get());
        dropSelf(ForgeweaveBlocks.FAUCET.get());

        // #104 / #903 / #1368 -- every ore uses vanilla's createOreDrop: Silk Touch drops the ore
        // block, anything else drops the raw item (brimspar: its crystal) with the ore Fortune bonus
        // and explosion decay, the same shape vanilla's iron and diamond ores use. Upstream 1.12's
        // BlockOre dropped the ore block itself; the raw item is Forgeweave's adaptation (#103). The
        // smeltery melts the ore block and the raw item the same, so Silk Touch adds no yield.
        // Brimspar's harvest blast is rolled in UnstableOreBlock before any loot, Silk Touch or not.
        add(ForgeweaveBlocks.COBALT_ORE.get(), block -> createOreDrop(block, ForgeweaveItems.RAW_COBALT.get()));
        add(ForgeweaveBlocks.ARDITE_ORE.get(), block -> createOreDrop(block, ForgeweaveItems.RAW_ARDITE.get()));
        add(ForgeweaveBlocks.BRIMSPAR_ORE.get(), block -> createOreDrop(block, ForgeweaveItems.BRIMSPAR_CRYSTAL.get()));

        // #206 -- storage blocks for cobalt/ardite/manyullyn/rose gold: plain self-drops, matching
        // vanilla's own iron/gold/copper/netherite storage blocks (no component worth keeping).
        dropSelf(ForgeweaveBlocks.COBALT_BLOCK.get());
        dropSelf(ForgeweaveBlocks.ARDITE_BLOCK.get());
        dropSelf(ForgeweaveBlocks.MANYULLYN_BLOCK.get());
        dropSelf(ForgeweaveBlocks.ROSE_GOLD_BLOCK.get());
        dropSelf(ForgeweaveBlocks.STEEL_BLOCK.get());
        dropSelf(ForgeweaveBlocks.KNIGHTSLIME_BLOCK.get()); // #232

        // #233 -- pig iron's storage block and firewood: plain self-drops (upstream's BlockMetal and
        // BlockFirewood override no loot either).
        dropSelf(ForgeweaveBlocks.PIG_IRON_BLOCK.get());
        dropSelf(ForgeweaveBlocks.FIREWOOD.get());

        dropSelf(ForgeweaveBlocks.AMETHYST_BRONZE_BLOCK.get());
        // #843 -- queen's slime and hepatizon storage blocks (closes #180).
        dropSelf(ForgeweaveBlocks.QUEENS_SLIME_BLOCK.get());
        dropSelf(ForgeweaveBlocks.HEPATIZON_BLOCK.get());

        // #275 -- clear glass and its 16 clear stained glass colors: plain self-drops, matching
        // upstream's BlockClearGlass/BlockClearStainedGlass (neither overrides loot).
        dropSelf(ForgeweaveBlocks.CLEAR_GLASS.get());
        dropSelf(ForgeweaveBlocks.BORDERLESS_CLEAR_GLASS.get()); // #1282
        dropSelf(ForgeweaveBlocks.GLINTING_BORDERLESS_CLEAR_GLASS.get());
        dropSelf(ForgeweaveBlocks.CLEAR_GLASS_PANE.get()); // #1494
        for (ForgeweaveBlocks.StainedGlassColor color : ForgeweaveBlocks.clearStainedGlassColors()) {
            dropSelf(color.block().get());
            dropSelf(color.borderless().get()); // #1282
            dropSelf(color.glinting().get());
            dropSelf(color.pane().get()); // #1494
        }

        // #839 / #929 -- Track B's ore family: createOreDrop like the ores above (#1368), dropping
        // the raw item, or the crystal for fulmenite (TrackBOre#dropsCrystal), which has no raw
        // storage block. Storage and raw-storage blocks are plain self-drops like every metal block.
        for (TrackBOre ore : TrackBOre.ALL) {
            if (ore.dropsCrystal()) {
                add(ForgeweaveBlocks.trackBOre(ore.id()).get(),
                        block -> createOreDrop(block, ForgeweaveItems.trackBCrystal(ore.id()).get()));
            } else {
                add(ForgeweaveBlocks.trackBOre(ore.id()).get(),
                        block -> createOreDrop(block, ForgeweaveItems.trackBRawItem(ore.id()).get()));
                dropSelf(ForgeweaveBlocks.trackBRawBlock(ore.id()).get());
            }
            dropSelf(ForgeweaveBlocks.trackBStorageBlock(ore.id()).get());
        }

        // #840 -- Track B's 18 alloy tool materials: alloy-only, so just the one storage block's
        // plain self-drop, matching pig_iron/hepatizon's own metal-block loot above.
        for (TrackBAlloy alloy : TrackBAlloy.ALL) {
            dropSelf(ForgeweaveBlocks.trackBAlloyBlock(alloy.id()).get());
        }
    }

    private LootTable.Builder tankDrop(Block block) {
        return tankDrop(block, ForgeweaveDataComponents.FLUID_CONTENT.get()).apply(keptLook(block));
    }

    /** A seared block drops itself, with its look on it if it keeps one. */
    private void searedDrop(Block block) {
        add(block, createSingleItemTable(block).apply(keptLook(block)));
    }

    /**
     * Copies the look onto the drop unless a core painted it. Naming the four painted values keeps this
     * right for every look added later.
     */
    private static LootItemFunction.Builder keptLook(Block block) {
        return CopyBlockState.copyState(block).copy(SearedTier.LOOK).when(InvertedLootItemCondition.invert(
                AnyOfCondition.anyOf(Arrays.stream(SmelteryCore.values()).map(SearedLook::painted)
                        .map(look -> LootItemBlockStatePropertyCondition.hasBlockStateProperties(block).setProperties(
                                StatePropertiesPredicate.Builder.properties().hasProperty(SearedTier.LOOK, look)))
                        .toArray(LootItemCondition.Builder[]::new))));
    }

    private LootTable.Builder tankDrop(Block block, DataComponentType<?> contents) {
        return LootTable.lootTable().withPool(applyExplosionCondition(block, LootPool.lootPool()
                .setRolls(ConstantValue.exactly(1.0F))
                .add(LootItem.lootTableItem(block)
                        .apply(CopyComponentsFunction.copyComponents(CopyComponentsFunction.Source.BLOCK_ENTITY)
                                .include(contents)))));
    }

    /**
     * A chest drops itself carrying whatever it held. The block entity only offers the component
     * when {@code chestsKeepInventory} is on, so with the option off this copies nothing and the
     * contents spill from {@code ChestBlock#onRemove} instead -- one gate, no config-dependent loot.
     */
    private LootTable.Builder chestDrop(Block block) {
        return LootTable.lootTable().withPool(applyExplosionCondition(block, LootPool.lootPool()
                .setRolls(ConstantValue.exactly(1.0F))
                .add(LootItem.lootTableItem(block)
                        .apply(CopyComponentsFunction.copyComponents(CopyComponentsFunction.Source.BLOCK_ENTITY)
                                .include(DataComponents.CONTAINER)))));
    }

    private LootTable.Builder retexturedTableDrop(Block block) {
        return LootTable.lootTable().withPool(applyExplosionCondition(block, LootPool.lootPool()
                .setRolls(ConstantValue.exactly(1.0F))
                .add(LootItem.lootTableItem(block)
                        .apply(CopyComponentsFunction.copyComponents(CopyComponentsFunction.Source.BLOCK_ENTITY)
                                .include(ForgeweaveDataComponents.TEXTURE.get())))));
    }

    @Override
    protected Iterable<Block> getKnownBlocks() {
        return ForgeweaveBlocks.BLOCKS.getEntries().stream().map(entry -> (Block) entry.get())::iterator;
    }
}
