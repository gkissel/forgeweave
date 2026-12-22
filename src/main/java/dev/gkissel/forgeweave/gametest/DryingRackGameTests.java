package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;
import dev.gkissel.forgeweave.block.TransferBridge;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.DryingRackBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.recipe.DryingRecipe;

/**
 * The Drying Rack (upstream 1.12's {@code BlockRack}/{@code TileDryingRack}): what it dries, how
 * long that takes, what a comparator and a hopper see, and how it orients when placed. Drying
 * runs for minutes, so the tests call the block entity's server tick directly rather than wait.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class DryingRackGameTests {

    /** Upstream's {@code 20 * 60 * 5}. */
    private static final int JERKY_TICKS = 6000;
    /** Upstream's {@code (int) (20 * 60 * 8.5)}. */
    private static final int LEATHER_TICKS = 10200;
    private static final BlockPos RACK = new BlockPos(1, 2, 1);

    @GameTest(template = "empty")
    public static void rawBeefDriesIntoBeefJerkyAfterExactlyFiveMinutes(GameTestHelper helper) {
        DryingRackBlockEntity rack = placeRack(helper);
        TransferBridge.ItemStore handler = rack.itemHandler();

        helper.assertTrue(handler.insertItem(DryingRackBlockEntity.SLOT_INPUT, new ItemStack(Items.BEEF, 5), false)
                .getCount() == 4, "a hopper hangs one item, not the whole stack");
        helper.assertValueEqual(rack.maxTime(), JERKY_TICKS, "beef dries for upstream's 5 minutes");
        helper.assertValueEqual(comparator(helper), 0, "nothing has dried yet");
        helper.assertTrue(handler.extractItem(DryingRackBlockEntity.SLOT_OUTPUT, 1, false).isEmpty(),
                "a hopper cannot pull the item that is still drying");

        tick(rack, JERKY_TICKS - 1);
        helper.assertTrue(rack.input().is(Items.BEEF) && rack.output().isEmpty(), "one tick early, still raw");

        tick(rack, 1);
        helper.assertTrue(rack.input().isEmpty(), "the raw beef is gone");
        helper.assertTrue(rack.output().is(ForgeweaveItems.BEEF_JERKY.get()), "it dried into beef jerky");
        helper.assertValueEqual(comparator(helper), 15, "a comparator reads 15 once something dried");
        helper.assertValueEqual(handler.insertItem(DryingRackBlockEntity.SLOT_INPUT, new ItemStack(Items.BEEF), false)
                .getCount(), 1, "no new input while the dried item waits");

        ItemStack pulled = handler.extractItem(DryingRackBlockEntity.SLOT_OUTPUT, 1, false);
        helper.assertTrue(pulled.is(ForgeweaveItems.BEEF_JERKY.get()), "a hopper takes the jerky");
        helper.assertValueEqual(comparator(helper), 0, "and the comparator drops back to 0");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void everyJerkyRowMatchesUpstream(GameTestHelper helper) {
        assertDries(helper, Items.ROTTEN_FLESH, ForgeweaveItems.MONSTER_JERKY.get(), JERKY_TICKS);
        assertDries(helper, Items.BEEF, ForgeweaveItems.BEEF_JERKY.get(), JERKY_TICKS);
        assertDries(helper, Items.CHICKEN, ForgeweaveItems.CHICKEN_JERKY.get(), JERKY_TICKS);
        assertDries(helper, Items.PORKCHOP, ForgeweaveItems.PORK_JERKY.get(), JERKY_TICKS);
        assertDries(helper, Items.MUTTON, ForgeweaveItems.MUTTON_JERKY.get(), JERKY_TICKS);
        assertDries(helper, Items.RABBIT, ForgeweaveItems.RABBIT_JERKY.get(), JERKY_TICKS);
        assertDries(helper, Items.COD, ForgeweaveItems.FISH_JERKY.get(), JERKY_TICKS);
        assertDries(helper, Items.SALMON, ForgeweaveItems.SALMON_JERKY.get(), JERKY_TICKS);
        assertDries(helper, Items.TROPICAL_FISH, ForgeweaveItems.CLOWNFISH_JERKY.get(), JERKY_TICKS);
        assertDries(helper, Items.PUFFERFISH, ForgeweaveItems.PUFFERFISH_JERKY.get(), JERKY_TICKS);
        assertDries(helper, Items.SLIME_BALL, ForgeweaveItems.slimeDrop(dev.gkissel.forgeweave.block.SlimeColour.GREEN).get(), JERKY_TICKS);
        assertDries(helper, Items.WET_SPONGE, Items.SPONGE, 2400);
        assertDries(helper, Items.OAK_SAPLING, Items.DEAD_BUSH, 7200);
        assertDries(helper, Items.COOKED_BEEF, Items.LEATHER, LEATHER_TICKS);
        assertDries(helper, ForgeweaveItems.SOGGY_SPAGHETTI.get(), ForgeweaveItems.COLD_SPAGHETTI.get(), 18000);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void grassKelpMudAndClayDry(GameTestHelper helper) {
        assertDries(helper, Items.KELP, Items.DRIED_KELP, 1200);
        assertDries(helper, Items.SHORT_GRASS, Items.DEAD_BUSH, 7200);
        assertDries(helper, Items.TALL_GRASS, Items.DEAD_BUSH, 7200);
        assertDries(helper, Items.FERN, Items.DEAD_BUSH, 7200);
        assertDries(helper, Items.LARGE_FERN, Items.DEAD_BUSH, 7200);
        assertDries(helper, Items.MUD, Items.CLAY, JERKY_TICKS);
        assertDries(helper, Items.CLAY_BALL, Items.BRICK, JERKY_TICKS);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void monsterJerkySmeltsIntoLeatherButRottenFleshDoesNot(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ItemStack leather = level.recipeAccess()
                .getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(new ItemStack(ForgeweaveItems.MONSTER_JERKY.get())), level)
                .map(holder -> holder.value().assemble(new SingleRecipeInput(new ItemStack(ForgeweaveItems.MONSTER_JERKY.get()))))
                .orElse(ItemStack.EMPTY);
        helper.assertTrue(leather.is(Items.LEATHER), "a furnace turns Monster Jerky into leather");
        helper.assertTrue(level.recipeAccess()
                        .getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(new ItemStack(Items.ROTTEN_FLESH)), level)
                        .map(holder -> !holder.value().assemble(new SingleRecipeInput(new ItemStack(Items.ROTTEN_FLESH))).is(Items.LEATHER))
                        .orElse(true),
                "rotten flesh does not smelt straight into leather");
        assertDries(helper, Items.ROTTEN_FLESH, ForgeweaveItems.MONSTER_JERKY.get(), JERKY_TICKS);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aClickFillsSixRacksInARowOneEach(GameTestHelper helper) {
        List<DryingRackBlockEntity> racks = placeRow(helper, 6);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BEEF, 10));

        racks.get(0).interact(player, InteractionHand.MAIN_HAND);
        for (DryingRackBlockEntity rack : racks) {
            helper.assertTrue(rack.input().is(Items.BEEF) && rack.input().getCount() == 1, "every rack in the row gets 1 beef");
        }
        helper.assertValueEqual(player.getMainHandItem().getCount(), 4, "6 beef leave the hand");

        racks.get(2).interact(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(racks.get(2).input().isEmpty() && racks.get(1).input().is(Items.BEEF),
                "taking still empties one rack at a time");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void stackedRacksConnectAndTheStackRunsOut(GameTestHelper helper) {
        DryingRackBlockEntity bottom = placeRack(helper);
        helper.setBlock(RACK.above(), ForgeweaveBlocks.DRYING_RACK.get());
        DryingRackBlockEntity top = helper.getBlockEntity(RACK.above(), DryingRackBlockEntity.class);
        helper.setBlock(RACK.offset(0, 0, 3), ForgeweaveBlocks.DRYING_RACK.get());
        DryingRackBlockEntity apart = helper.getBlockEntity(RACK.offset(0, 0, 3), DryingRackBlockEntity.class);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.CHICKEN, 5));

        bottom.interact(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(bottom.input().is(Items.CHICKEN) && top.input().is(Items.CHICKEN),
                "both racks of a 2-high stack get 1 chicken");
        helper.assertValueEqual(player.getMainHandItem().getCount(), 3, "2 chicken leave the hand");
        helper.assertTrue(apart.input().isEmpty(), "a rack that touches neither stays empty");

        List<DryingRackBlockEntity> row = placeRow(helper, 4, 6);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COD, 2));
        row.get(0).interact(player, InteractionHand.MAIN_HAND);
        long filled = row.stream().filter(rack -> rack.input().is(Items.COD)).count();
        helper.assertValueEqual((int) filled, 2, "a stack of 2 fills 2 racks of a row of 4");
        helper.assertTrue(player.getMainHandItem().isEmpty(), "and runs out");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void filledRacksAreSkippedAndCreativeKeepsTheStack(GameTestHelper helper) {
        List<DryingRackBlockEntity> racks = placeRow(helper, 3);
        racks.get(1).itemHandler().insertItem(DryingRackBlockEntity.SLOT_INPUT, new ItemStack(Items.STICK), false);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.MUTTON, 5));

        racks.get(0).interact(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(racks.get(1).output().is(Items.STICK) && racks.get(1).input().isEmpty(),
                "the rack holding a stick keeps it");
        helper.assertTrue(racks.get(0).input().is(Items.MUTTON) && racks.get(2).input().is(Items.MUTTON),
                "the racks on both sides of it get mutton");
        helper.assertValueEqual(player.getMainHandItem().getCount(), 3, "only 2 mutton leave the hand");

        List<DryingRackBlockEntity> creativeRow = placeRow(helper, 3, 4);
        Player creative = helper.makeMockPlayer(GameType.CREATIVE);
        creative.getAbilities().instabuild = true; // the mock player's abilities do not follow its game type
        creative.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SALMON, 5));
        creativeRow.get(0).interact(creative, InteractionHand.MAIN_HAND);
        for (DryingRackBlockEntity rack : creativeRow) {
            helper.assertTrue(rack.input().is(Items.SALMON), "creative fills every rack too");
        }
        helper.assertValueEqual(creative.getMainHandItem().getCount(), 5, "without using up the stack");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void oneClickReachesAtMostSixtyFourRacks(GameTestHelper helper) {
        // A 14 by 5 wall of 70 racks, one already holding a stick next to the clicked corner. The
        // fill visits 64 racks, the stick's included, so 63 get beef and 1 beef stays in the hand.
        List<DryingRackBlockEntity> wall = new java.util.ArrayList<>();
        for (int y = 1; y <= 5; y++) {
            for (int x = 0; x < 14; x++) {
                BlockPos pos = new BlockPos(x, y, 1);
                helper.setBlock(pos, ForgeweaveBlocks.DRYING_RACK.get());
                wall.add(helper.getBlockEntity(pos, DryingRackBlockEntity.class));
            }
        }
        wall.get(1).itemHandler().insertItem(DryingRackBlockEntity.SLOT_INPUT, new ItemStack(Items.STICK), false);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BEEF, 64));

        wall.get(0).interact(player, InteractionHand.MAIN_HAND);
        long filled = wall.stream().filter(rack -> rack.input().is(Items.BEEF)).count();
        helper.assertValueEqual((int) filled, DryingRackBlockEntity.MAX_CONNECTED_RACKS - 1, "racks filled");
        helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "beef left in the hand");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void dryingPercentFollowsTheTimer(GameTestHelper helper) {
        DryingRackBlockEntity rack = placeRack(helper);
        helper.assertValueEqual(rack.dryingPercent(), -1, "an empty rack shows no percentage");
        rack.itemHandler().insertItem(DryingRackBlockEntity.SLOT_INPUT, new ItemStack(Items.BEEF), false);
        helper.assertValueEqual(rack.dryingPercent(), 0, "just hung");
        tick(rack, JERKY_TICKS / 2);
        helper.assertValueEqual(rack.dryingPercent(), 50, "halfway");
        tick(rack, JERKY_TICKS / 2);
        helper.assertValueEqual(rack.dryingPercent(), -1, "dried, nothing is drying any more");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void jerkyCarriesUpstreamsNutrition(GameTestHelper helper) {
        assertFood(helper, ForgeweaveItems.MONSTER_JERKY.get(), 4, 0.4f);
        assertFood(helper, ForgeweaveItems.BEEF_JERKY.get(), 8, 1f);
        assertFood(helper, ForgeweaveItems.CHICKEN_JERKY.get(), 6, 0.8f);
        assertFood(helper, ForgeweaveItems.PORK_JERKY.get(), 8, 1f);
        assertFood(helper, ForgeweaveItems.MUTTON_JERKY.get(), 6, 1f);
        assertFood(helper, ForgeweaveItems.RABBIT_JERKY.get(), 5, 0.8f);
        assertFood(helper, ForgeweaveItems.FISH_JERKY.get(), 5, 0.8f);
        assertFood(helper, ForgeweaveItems.SALMON_JERKY.get(), 6, 1f);
        assertFood(helper, ForgeweaveItems.CLOWNFISH_JERKY.get(), 3, 0.8f);
        assertFood(helper, ForgeweaveItems.PUFFERFISH_JERKY.get(), 3, 0.8f);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void anItemWithNoRowHangsWithoutDrying(GameTestHelper helper) {
        DryingRackBlockEntity rack = placeRack(helper);
        rack.itemHandler().insertItem(DryingRackBlockEntity.SLOT_INPUT, new ItemStack(Items.STICK), false);
        helper.assertTrue(rack.output().is(Items.STICK) && rack.input().isEmpty(),
                "upstream moves an undryable item straight to the output");
        helper.assertValueEqual(rack.maxTime(), 0, "and never starts a timer for it");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theLeatherToggleSwitchesTheCookedMeatRows(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        helper.assertTrue(DryingRecipe.find(level, new ItemStack(Items.COOKED_PORKCHOP)).isPresent(),
                "on by default, cooked meat dries into leather");
        ForgeweaveConfig.LEATHER_DRYING_RECIPE.set(false);
        try {
            helper.assertTrue(DryingRecipe.find(level, new ItemStack(Items.COOKED_PORKCHOP)).isEmpty(),
                    "off, the leather rows no longer match");
            helper.assertTrue(DryingRecipe.find(level, new ItemStack(Items.PORKCHOP)).isPresent(),
                    "and jerky is unaffected");
        } finally {
            ForgeweaveConfig.LEATHER_DRYING_RECIPE.set(true);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void usingTheRackHangsOneItemAndTakesItBack(GameTestHelper helper) {
        DryingRackBlockEntity rack = placeRack(helper);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.CHICKEN, 3));

        rack.interact(player, InteractionHand.MAIN_HAND);
        helper.assertValueEqual(player.getMainHandItem().getCount(), 2, "one chicken leaves the hand");
        helper.assertTrue(rack.input().is(Items.CHICKEN), "and hangs on the rack");

        rack.interact(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(rack.input().isEmpty(), "using it again takes the item back");
        helper.assertValueEqual(player.getInventory().countItem(Items.CHICKEN), 3, "into the player's inventory");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theRackGoesOnFloorWallAndCeiling(GameTestHelper helper) {
        BlockPos support = helper.absolutePos(new BlockPos(2, 2, 2));
        helper.getLevel().setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        BlockState floor = placementState(helper, player, support, Direction.UP);
        helper.assertTrue(floor.getValue(FaceAttachedHorizontalDirectionalBlock.FACE) == AttachFace.FLOOR,
                "clicking a block's top puts the rack on the floor");
        BlockState ceiling = placementState(helper, player, support, Direction.DOWN);
        helper.assertTrue(ceiling.getValue(FaceAttachedHorizontalDirectionalBlock.FACE) == AttachFace.CEILING,
                "clicking its underside hangs the rack from the ceiling");
        BlockState wall = placementState(helper, player, support, Direction.EAST);
        helper.assertTrue(wall.getValue(FaceAttachedHorizontalDirectionalBlock.FACE) == AttachFace.WALL
                        && wall.getValue(FaceAttachedHorizontalDirectionalBlock.FACING) == Direction.EAST,
                "clicking its side puts the rack on that wall, facing out");

        // Upstream: a rack placed against a rack copies its orientation, so a row can float.
        BlockPos first = support.above();
        helper.getLevel().setBlockAndUpdate(first, wall);
        BlockState copied = placementState(helper, player, first, Direction.UP);
        helper.assertTrue(copied == wall, "a rack placed against a rack copies its face and facing");
        helper.assertTrue(wall.canSurvive(helper.getLevel(), first.above(5)), "a rack needs no support");

        helper.assertTrue(!floor.getShape(helper.getLevel(), first).equals(ceiling.getShape(helper.getLevel(), first)),
                "floor and ceiling racks have upstream's different bounds");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void threeSlabsMakeARackTexturedByTheSlab(GameTestHelper helper) {
        ItemStack slab = new ItemStack(Items.BIRCH_SLAB);
        CraftingInput grid = CraftingInput.of(3, 1, List.of(slab, slab, slab));
        ItemStack rack = helper.getLevel().recipeAccess().getRecipeFor(RecipeType.CRAFTING, grid, helper.getLevel())
                .map(holder -> holder.value().assemble(grid))
                .orElse(ItemStack.EMPTY);
        helper.assertTrue(rack.is(ForgeweaveItems.DRYING_RACK.get()), "three slabs in a row make a drying rack");
        helper.assertValueEqual(rack.get(ForgeweaveDataComponents.TEXTURE.get()),
                BuiltInRegistries.BLOCK.getKey(Blocks.BIRCH_SLAB), "textured by the slab it was made from");

        ForgeweaveConfig.GADGETS.set(false);
        try {
            helper.assertTrue(helper.getLevel().recipeAccess()
                            .getRecipeFor(RecipeType.CRAFTING, grid, helper.getLevel()).isEmpty(),
                    "with gadgets off, the rack cannot be crafted");
        } finally {
            ForgeweaveConfig.GADGETS.set(true);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void breakingTheRackDropsTheRackAndItsItem(GameTestHelper helper) {
        DryingRackBlockEntity rack = placeRack(helper);
        rack.itemHandler().insertItem(DryingRackBlockEntity.SLOT_INPUT, new ItemStack(Items.MUTTON), false);
        helper.getLevel().destroyBlock(helper.absolutePos(RACK), true);
        helper.assertItemEntityPresent(Items.MUTTON, RACK, 2.0);
        helper.assertItemEntityPresent(ForgeweaveItems.DRYING_RACK.get(), RACK, 2.0);
        helper.succeed();
    }

    private static DryingRackBlockEntity placeRack(GameTestHelper helper) {
        helper.setBlock(RACK, ForgeweaveBlocks.DRYING_RACK.get());
        return helper.getBlockEntity(RACK, DryingRackBlockEntity.class);
    }

    private static List<DryingRackBlockEntity> placeRow(GameTestHelper helper, int length) {
        return placeRow(helper, length, RACK.getZ());
    }

    /** {@code length} racks side by side along x, from {@link #RACK}'s x and y, at row {@code z}. */
    private static List<DryingRackBlockEntity> placeRow(GameTestHelper helper, int length, int z) {
        List<DryingRackBlockEntity> racks = new java.util.ArrayList<>();
        for (int i = 0; i < length; i++) {
            BlockPos pos = new BlockPos(RACK.getX() + i, RACK.getY(), z);
            helper.setBlock(pos, ForgeweaveBlocks.DRYING_RACK.get());
            racks.add(helper.getBlockEntity(pos, DryingRackBlockEntity.class));
        }
        return racks;
    }

    private static int comparator(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(RACK);
        return helper.getLevel().getBlockState(pos).getAnalogOutputSignal(helper.getLevel(), pos, Direction.NORTH);
    }

    private static void tick(DryingRackBlockEntity rack, int ticks) {
        for (int i = 0; i < ticks; i++) {
            rack.serverTick();
        }
    }

    private static void assertDries(GameTestHelper helper, net.minecraft.world.level.ItemLike input,
            net.minecraft.world.level.ItemLike result, int ticks) {
        DryingRecipe recipe = DryingRecipe.find(helper.getLevel(), new ItemStack(input))
                .orElseThrow(() -> new AssertionError("no drying row for " + input)).value();
        helper.assertTrue(recipe.result().is(result.asItem()), input + " should dry into " + result);
        helper.assertValueEqual(recipe.time(), ticks, input + " drying time");
    }

    private static void assertFood(GameTestHelper helper, net.minecraft.world.item.Item item, int nutrition, float modifier) {
        net.minecraft.world.food.FoodProperties food = new ItemStack(item).get(net.minecraft.core.component.DataComponents.FOOD);
        helper.assertTrue(food != null, item + " is food");
        helper.assertValueEqual(food.nutrition(), nutrition, item + " nutrition");
        helper.assertTrue(Math.abs(food.saturation() - nutrition * modifier * 2f) < 1e-4f, item + " saturation");
        helper.assertTrue(!food.canAlwaysEat(), item + " is not always edible");
    }

    private static BlockState placementState(GameTestHelper helper, Player player, BlockPos against, Direction face) {
        Vec3 hit = Vec3.atCenterOf(against).relative(face, 0.5);
        BlockPlaceContext context = new BlockPlaceContext(helper.getLevel(), player, InteractionHand.MAIN_HAND,
                new ItemStack(ForgeweaveItems.DRYING_RACK.get()), new BlockHitResult(hit, face, against, false));
        return ForgeweaveBlocks.DRYING_RACK.get().getStateForPlacement(context);
    }
}
