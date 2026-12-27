package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedFurnaceBlockEntity;
import dev.gkissel.forgeweave.block.SearedReservoirBlockEntity;
import dev.gkissel.forgeweave.block.SearedTier;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.jei.RecipeViewerContent;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;

/**
 * Issue #1476's thirteen decorative seared blocks in a running world: they are smeltery, Seared
 * Furnace and Seared Reservoir wall and floor, they follow the core's tier, and they are made, melted,
 * dropped and switched off without a block gained or lost.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class DecorativeSearedGameTests {

    /** The three chains, each with the shape of Seared Bricks that starts it as {width, height}. */
    private record Chain(int width, int height, List<Block> blocks) {}

    private static List<Chain> chains() {
        return List.of(
                new Chain(2, 1, List.of(ForgeweaveBlocks.SEARED_LONG_BRICKS.get(), ForgeweaveBlocks.SEARED_SMOOTH_COURSES.get(),
                        ForgeweaveBlocks.SEARED_HERRINGBONE.get(), ForgeweaveBlocks.SEARED_WEAVE.get())),
                new Chain(2, 2, List.of(ForgeweaveBlocks.SEARED_FRAME.get(), ForgeweaveBlocks.SEARED_CHISELED_STONE.get(),
                        ForgeweaveBlocks.SEARED_BRACE.get(), ForgeweaveBlocks.SEARED_RIVETED_PLATE.get(),
                        ForgeweaveBlocks.SEARED_RUNES.get())),
                new Chain(1, 2, List.of(ForgeweaveBlocks.SEARED_PILLAR.get(), ForgeweaveBlocks.SEARED_ROPE_TRIM.get(),
                        ForgeweaveBlocks.SEARED_HONEYCOMB.get(), ForgeweaveBlocks.SEARED_SCALES.get())));
    }

    private static List<Block> decorative() {
        return ForgeweaveBlocks.DECORATIVE_SEARED.stream().<Block>map(block -> block.get()).toList();
    }

    /** The flat patterns that were there before, cobblestone left out. */
    private static List<Block> older() {
        return List.of(ForgeweaveBlocks.SEARED_STONE.get(), ForgeweaveBlocks.SEARED_PAVER.get(),
                ForgeweaveBlocks.SEARED_BRICKS.get(), ForgeweaveBlocks.SEARED_CRACKED_BRICKS.get(),
                ForgeweaveBlocks.SEARED_FANCY_BRICKS.get(), ForgeweaveBlocks.SEARED_SQUARE_BRICKS.get(),
                ForgeweaveBlocks.SEARED_TRIANGLE_BRICKS.get(), ForgeweaveBlocks.SEARED_SMALL_BRICKS.get(),
                ForgeweaveBlocks.SEARED_ROAD.get(), ForgeweaveBlocks.SEARED_TILE.get(), ForgeweaveBlocks.SEARED_CREEPER.get());
    }

    // ------------------------------------------------------------------------- the multiblocks

    /** Floor and walls all of one block, thirteen times over on the same spot. */
    @GameTest(template = "smeltery")
    public static void aSmelteryFormsWithEachBlockInWallAndFloor(GameTestHelper helper) {
        for (Block block : decorative()) {
            helper.setBlock(SmelteryGameTests.CORE_POS, Blocks.AIR);
            SmelteryGameTests.buildWalls(helper, 1, 1, 2);
            replaceBricks(helper, 3, 4, List.of(block));
            SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.STANDARD_CORE.get());
            SmelteryControllerBlockEntity core = helper.getBlockEntity(SmelteryGameTests.CORE_POS, SmelteryControllerBlockEntity.class);
            helper.assertTrue(core.isFormed(), "a smeltery of " + block + " did not form: " + core.lastResult().getString());
            helper.assertBlockPresent(block, new BlockPos(1, 1, 1));
        }
        helper.succeed();
    }

    @GameTest(template = "smeltery")
    public static void aSearedFurnaceFormsWithEachBlock(GameTestHelper helper) {
        for (Block block : decorative()) {
            helper.setBlock(SearedFurnaceGameTests.CORE_POS, Blocks.AIR);
            SearedFurnaceGameTests.buildFurnace(helper, 1, 1, 1);
            replaceBricks(helper, 3, 4, List.of(block));
            SearedFurnaceBlockEntity furnace = SearedFurnaceGameTests.placeController(helper);
            helper.assertTrue(furnace.isFormed(), "a furnace of " + block + " did not form: " + furnace.lastResult().getString());
        }
        helper.succeed();
    }

    @GameTest(template = "smeltery")
    public static void aSearedReservoirFormsWithEachBlock(GameTestHelper helper) {
        for (Block block : decorative()) {
            helper.setBlock(SearedReservoirGameTests.CORE_POS, Blocks.AIR);
            SearedReservoirGameTests.buildReservoir(helper, 1, 1, 1);
            replaceBricks(helper, 3, 4, List.of(block));
            SearedReservoirBlockEntity reservoir = SearedReservoirGameTests.placeController(helper);
            helper.assertTrue(reservoir.isFormed(),
                    "a reservoir of " + block + " did not form: " + reservoir.lastResult().getString());
        }
        helper.succeed();
    }

    /** The tier wave reaches all thirteen, and a pillar lying on its side stays on its side. */
    @GameTest(template = "smeltery", timeoutTicks = 200)
    public static void theCoresTierReachesEveryBlockAndLeavesThePillarsAxis(GameTestHelper helper) {
        SmelteryGameTests.buildWalls(helper, 3, 3, 2);
        replaceBricks(helper, 5, 4, decorative());
        BlockPos lying = new BlockPos(1, 1, 1);
        helper.setBlock(lying, ForgeweaveBlocks.SEARED_PILLAR.get().defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.NETHER_CORE.get());

        helper.succeedWhen(() -> {
            List<Block> seen = new ArrayList<>();
            for (BlockPos pos : BlockPos.betweenClosed(BlockPos.ZERO, new BlockPos(4, 4, 4))) {
                BlockState state = helper.getBlockState(pos);
                if (ForgeweaveBlocks.isDecorativeSeared(state.getBlock())) {
                    helper.assertValueEqual(state.getValue(SearedTier.TIER), SmelteryCore.NETHER, "tier of " + state);
                    seen.add(state.getBlock());
                }
            }
            helper.assertTrue(seen.containsAll(decorative()), "the shell must hold all thirteen, it holds " + seen);
            helper.assertValueEqual(helper.getBlockState(lying).getValue(RotatedPillarBlock.AXIS), Direction.Axis.X,
                    "axis of the lying pillar");
        });
    }

    /** Swaps every Seared Bricks in the test area for {@code blocks}, taken in turn. */
    private static void replaceBricks(GameTestHelper helper, int width, int height, List<Block> blocks) {
        int next = 0;
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.ZERO, new BlockPos(width - 1, height, width - 1))) {
            if (helper.getBlockState(pos).is(ForgeweaveBlocks.SEARED_BRICKS.get())) {
                helper.setBlock(pos, blocks.get(next++ % blocks.size()));
            }
        }
    }

    // ----------------------------------------------------------------------------- the recipes

    /**
     * 24 patterns, each cut into the 23 others one for one and never into itself. Cobblestone takes no
     * part, and cracked bricks come out of the stonecutter but do not go in.
     */
    @GameTest(template = "empty")
    public static void theStonecutterTurnsEveryPatternIntoEveryOther(GameTestHelper helper) {
        List<Block> patterns = Stream.concat(older().stream(), decorative().stream()).toList();
        for (Block from : patterns) {
            List<ItemStack> cuts = cuts(helper, from);
            boolean deadEnd = from == ForgeweaveBlocks.SEARED_CRACKED_BRICKS.get();
            for (Block to : patterns) {
                List<Integer> counts = cuts.stream().filter(cut -> cut.is(to.asItem())).map(ItemStack::getCount).toList();
                helper.assertTrue(counts.equals(from == to || deadEnd ? List.of() : List.of(1)), from + " into " + to + " gives " + counts);
            }
            helper.assertTrue(cuts.stream().noneMatch(cut -> cut.is(ForgeweaveBlocks.SEARED_COBBLESTONE.get().asItem())),
                    from + " must not cut into cobblestone");
        }
        helper.assertTrue(cuts(helper, ForgeweaveBlocks.SEARED_COBBLESTONE.get()).stream()
                .noneMatch(cut -> patterns.stream().anyMatch(pattern -> cut.is(pattern.asItem()))),
                "cobblestone must not cut into a pattern");
        helper.succeed();
    }

    /**
     * Without a stonecutter: a shape of Seared Bricks gives as many of a chain's first block, each block
     * swaps for the next one for one, and the last goes back to Seared Bricks. Exactly one recipe answers
     * every step, so nothing shadows the 1.12 cycle, which is walked here too.
     */
    @GameTest(template = "empty")
    public static void theCraftingTableChainsReachEveryBlockAndGainNothing(GameTestHelper helper) {
        List<Block> reached = new ArrayList<>();
        for (Chain chain : chains()) {
            int bricks = chain.width() * chain.height();
            assertCrafts(helper, ForgeweaveBlocks.SEARED_BRICKS.get(), chain.width(), chain.height(), chain.blocks().getFirst(), bricks);
            for (int i = 0; i < chain.blocks().size(); i++) {
                Block to = i + 1 < chain.blocks().size() ? chain.blocks().get(i + 1) : ForgeweaveBlocks.SEARED_BRICKS.get();
                assertCrafts(helper, chain.blocks().get(i), 1, 1, to, 1);
            }
            helper.assertTrue(chain.blocks().size() <= 5, "every block is at most five crafts from Seared Bricks");
            reached.addAll(chain.blocks());
        }
        helper.assertTrue(reached.size() == 13 && reached.containsAll(decorative()), "the chains reach " + reached);

        List<Block> cycle = List.of(ForgeweaveBlocks.SEARED_STONE.get(), ForgeweaveBlocks.SEARED_PAVER.get(),
                ForgeweaveBlocks.SEARED_BRICKS.get(), ForgeweaveBlocks.SEARED_FANCY_BRICKS.get(),
                ForgeweaveBlocks.SEARED_SQUARE_BRICKS.get(), ForgeweaveBlocks.SEARED_TRIANGLE_BRICKS.get(),
                ForgeweaveBlocks.SEARED_CREEPER.get(), ForgeweaveBlocks.SEARED_SMALL_BRICKS.get(),
                ForgeweaveBlocks.SEARED_TILE.get(), ForgeweaveBlocks.SEARED_ROAD.get(), ForgeweaveBlocks.SEARED_PAVER.get());
        for (int i = 0; i + 1 < cycle.size(); i++) {
            assertCrafts(helper, cycle.get(i), 1, 1, cycle.get(i + 1), 1);
        }
        helper.succeed();
    }

    /**
     * Smelting pays experience, so nothing smelted out of a seared block may lead back to that block, or a
     * furnace and a stonecutter would make experience out of nothing. Seared Bricks smelt into cracked ones,
     * which have to stay a dead end.
     */
    @GameTest(template = "empty")
    public static void noRecipeLeadsFromASmeltedPatternBackToWhatWasSmelted(GameTestHelper helper) {
        Item bricks = ForgeweaveBlocks.SEARED_BRICKS.get().asItem();
        Item cracked = ForgeweaveBlocks.SEARED_CRACKED_BRICKS.get().asItem();
        // The walk has to see both kinds of recipe, or finding no way back would prove nothing.
        helper.assertTrue(reachable(helper, ForgeweaveBlocks.SEARED_WEAVE.get().asItem()).contains(bricks),
                "Seared Weave must lead back to Seared Bricks");
        helper.assertTrue(reachable(helper, cracked).contains(ForgeweaveBlocks.SEARED_STAIRS_CRACKED_BRICKS.get().asItem()),
                "cracked bricks must lead to their own stairs");
        helper.assertFalse(reachable(helper, cracked).contains(bricks), "cracked bricks must not lead back to Seared Bricks");

        List<Item> smelted = new ArrayList<>();
        List<Block> blocks = Stream.of(older(), decorative(), List.of(ForgeweaveBlocks.SEARED_COBBLESTONE.get()))
                .<Block>flatMap(List::stream).toList();
        for (Block block : blocks) {
            ItemStack stack = new ItemStack(block);
            for (RecipeHolder<?> holder : helper.getLevel().recipeAccess().recipeMap().values()) {
                if (holder.value().getType() != RecipeType.SMELTING
                        || holder.value().placementInfo().ingredients().stream().noneMatch(input -> input.test(stack))) {
                    continue;
                }
                smelted.add(stack.getItem());
                for (Item result : results(helper, holder.value())) {
                    helper.assertFalse(reachable(helper, result).contains(stack.getItem()),
                            block + " smelts into " + result + ", which must not lead back to it");
                }
            }
        }
        helper.assertTrue(smelted.contains(bricks), "Seared Bricks must smelt into cracked ones, found " + smelted);
        helper.succeed();
    }

    /**
     * Every item Forgeweave's crafting and stonecutter recipes can turn {@code start} into, however many
     * steps it takes. An item counts as usable if one slot of the recipe takes it, whatever the others need.
     */
    private static Set<Item> reachable(GameTestHelper helper, Item start) {
        List<Recipe<?>> recipes = new ArrayList<>();
        for (RecipeHolder<?> holder : helper.getLevel().recipeAccess().recipeMap().values()) {
            RecipeType<?> type = holder.value().getType();
            if (holder.id().identifier().getNamespace().equals(Forgeweave.MODID)
                    && (type == RecipeType.CRAFTING || type == RecipeType.STONECUTTING)) {
                recipes.add(holder.value());
            }
        }
        Set<Item> reached = new HashSet<>();
        List<Item> next = new ArrayList<>(List.of(start));
        while (!next.isEmpty()) {
            ItemStack stack = new ItemStack(next.removeLast());
            for (Recipe<?> recipe : recipes) {
                if (recipe.placementInfo().ingredients().stream().anyMatch(input -> input.test(stack))) {
                    results(helper, recipe).stream().filter(reached::add).forEach(next::add);
                }
            }
        }
        return reached;
    }

    private static List<Item> results(GameTestHelper helper, Recipe<?> recipe) {
        return recipe.display().stream()
                .map(display -> display.result().resolveForFirstStack(SlotDisplayContext.fromLevel(helper.getLevel())))
                .filter(stack -> !stack.isEmpty()).map(ItemStack::getItem).toList();
    }

    /** Every pattern melts into the same 288 mB, so no swap is worth anything in the smeltery either. */
    @GameTest(template = "empty")
    public static void everyPatternMeltsIntoTheSameAmount(GameTestHelper helper) {
        MeltingRecipe bricks = melting(helper, ForgeweaveBlocks.SEARED_BRICKS.get());
        helper.assertValueEqual(bricks.amount(), 288, "seared stone in one Seared Bricks");
        for (Block block : Stream.concat(older().stream(), decorative().stream()).toList()) {
            MeltingRecipe recipe = melting(helper, block);
            helper.assertValueEqual(recipe.amount(), bricks.amount(), "seared stone in " + block);
            helper.assertTrue(recipe.fluid() == bricks.fluid(), block + " must melt into seared stone");
        }
        helper.succeed();
    }

    /** One of itself, from any tier and any axis, and a pickaxe is the right tool. */
    @GameTest(template = "empty")
    public static void eachBlockDropsItselfWhateverItsState(GameTestHelper helper) {
        ItemStack pickaxe = new ItemStack(Items.WOODEN_PICKAXE);
        for (Block block : decorative()) {
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                List<ItemStack> drops = Block.getDrops(state, helper.getLevel(), helper.absolutePos(BlockPos.ZERO), null, null, ItemStack.EMPTY);
                helper.assertTrue(drops.size() == 1 && drops.get(0).is(block.asItem()) && drops.get(0).getCount() == 1,
                        state + " dropped " + drops);
                helper.assertTrue(pickaxe.isCorrectToolForDrops(state) && pickaxe.getDestroySpeed(state) > 1.0F,
                        "a pickaxe must mine " + state);
            }
        }
        helper.succeed();
    }

    /**
     * {@code decorativeSearedBlocks} off, which is also what the classic preset does: nothing makes one
     * any more, while one a player already has still builds a smeltery and turns back into Seared Bricks.
     */
    @GameTest(template = "smeltery")
    public static void switchedOffNothingMakesOneButTheOnesThatExistStillWork(GameTestHelper helper) {
        ForgeweaveConfig.DECORATIVE_SEARED_BLOCKS.set(false);
        try {
            for (Block from : Stream.concat(older().stream(), decorative().stream()).toList()) {
                helper.assertTrue(cuts(helper, from).stream().noneMatch(cut -> decorative().stream().anyMatch(to -> cut.is(to.asItem()))),
                        from + " must not cut into a decorative block");
                helper.assertTrue(cuts(helper, from).stream().anyMatch(cut -> cut.is(ForgeweaveBlocks.SEARED_BRICKS.get().asItem()))
                        || from == ForgeweaveBlocks.SEARED_BRICKS.get()
                        || from == ForgeweaveBlocks.SEARED_CRACKED_BRICKS.get(), from + " must still cut into Seared Bricks");
            }
            for (Chain chain : chains()) {
                helper.assertTrue(crafts(helper, ForgeweaveBlocks.SEARED_BRICKS.get(), chain.width(), chain.height()).isEmpty(),
                        "Seared Bricks must not craft into " + chain.blocks().getFirst());
                assertCrafts(helper, chain.blocks().getLast(), 1, 1, ForgeweaveBlocks.SEARED_BRICKS.get(), 1);
            }
            // The recipe viewers drop what makes one and also the three ways back, which would show the blocks.
            Set<String> hidden = RecipeViewerContent.disabledCrafting(
                    helper.getLevel().recipeAccess().recipeMap().byType(RecipeType.CRAFTING)).stream()
                    .map(holder -> holder.id().identifier().getPath()).collect(Collectors.toSet());
            Set<String> expected = decorative().stream().map(block -> BuiltInRegistries.BLOCK.getKey(block).getPath())
                    .collect(Collectors.toSet());
            chains().forEach(chain -> expected.add("seared_bricks_from_"
                    + BuiltInRegistries.BLOCK.getKey(chain.blocks().getLast()).getPath()));
            helper.assertTrue(hidden.equals(expected), "the viewers must hide " + expected + ", they hide " + hidden);

            SmelteryGameTests.buildWalls(helper, 1, 1, 2);
            replaceBricks(helper, 3, 4, decorative());
            SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.STANDARD_CORE.get());
            helper.assertTrue(helper.getBlockEntity(SmelteryGameTests.CORE_POS, SmelteryControllerBlockEntity.class).isFormed(),
                    "blocks already placed must stay smeltery wall and floor");
        } finally {
            ForgeweaveConfig.DECORATIVE_SEARED_BLOCKS.set(true);
        }
        helper.succeed();
    }

    private static MeltingRecipe melting(GameTestHelper helper, Block block) {
        return MeltingRecipe.find(helper.getLevel().registryAccess(), new ItemStack(block))
                .orElseThrow(() -> new IllegalStateException(block + " does not melt"));
    }

    private static List<ItemStack> cuts(GameTestHelper helper, Block from) {
        SingleRecipeInput input = new SingleRecipeInput(new ItemStack(from));
        return helper.getLevel().recipeAccess().recipeMap().getRecipesFor(RecipeType.STONECUTTING, input, helper.getLevel())
                .map(match -> match.value().assemble(input))
                .toList();
    }

    /** What every recipe matching a {@code width} by {@code height} block of {@code from} makes. */
    private static List<ItemStack> crafts(GameTestHelper helper, Block from, int width, int height) {
        CraftingInput input = CraftingInput.of(width, height, Collections.nCopies(width * height, new ItemStack(from)));
        return helper.getLevel().recipeAccess().recipeMap().getRecipesFor(RecipeType.CRAFTING, input, helper.getLevel())
                .map(match -> match.value().assemble(input))
                .toList();
    }

    private static void assertCrafts(GameTestHelper helper, Block from, int width, int height, Block to, int count) {
        List<ItemStack> made = crafts(helper, from, width, height);
        helper.assertTrue(made.size() == 1 && made.get(0).is(to.asItem()) && made.get(0).getCount() == count,
                width + "x" + height + " " + from + " must craft into " + count + " " + to + " and nothing else, got " + made);
    }
}
