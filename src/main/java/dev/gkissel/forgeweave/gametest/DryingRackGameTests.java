package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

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
        IItemHandler handler = rack.itemHandler();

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
        ItemStack rack = helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, helper.getLevel())
                .map(holder -> holder.value().assemble(grid, helper.getLevel().registryAccess()))
                .orElse(ItemStack.EMPTY);
        helper.assertTrue(rack.is(ForgeweaveItems.DRYING_RACK.get()), "three slabs in a row make a drying rack");
        helper.assertValueEqual(rack.get(ForgeweaveDataComponents.TEXTURE.get()),
                BuiltInRegistries.BLOCK.getKey(Blocks.BIRCH_SLAB), "textured by the slab it was made from");

        ForgeweaveConfig.GADGETS.set(false);
        try {
            helper.assertTrue(helper.getLevel().getRecipeManager()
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
        return helper.getBlockEntity(RACK);
    }

    private static int comparator(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(RACK);
        return helper.getLevel().getBlockState(pos).getAnalogOutputSignal(helper.getLevel(), pos);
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
