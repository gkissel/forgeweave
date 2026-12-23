package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.BrownstoneBlock;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;

/**
 * The brownstone family against tinkers-1.12 @ {@code c01173c0} (NOTICE.md): the
 * {@code BlockBrownstone#onEntityWalk} boost on every shape, and the recipes that make brownstone
 * at all ({@code recipes/gadgets/brownstone/block/rough_bricks.json}, {@code paver_default.json},
 * {@code TinkerGadgets}'s two {@code addSmelting} calls).
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class BrownstoneGameTests {

    private static final Vec3 MOTION = new Vec3(0.1, -0.08, 0.2);

    /** Land: x and z times 1.25, y untouched, on the block, its slab and its stairs alike. */
    @GameTest(template = "empty")
    public static void everyShapeSpeedsUpAWalkerOnLand(GameTestHelper helper) {
        for (Block block : List.of(ForgeweaveBlocks.BROWNSTONE_ROAD.block().get(),
                ForgeweaveBlocks.BROWNSTONE_ROAD.slab().get(), ForgeweaveBlocks.BROWNSTONE_ROAD.stairs().get())) {
            assertBoost(helper, block, new BlockPos(1, 1, 1), BrownstoneBlock.LAND_BOOST);
        }
        helper.succeed();
    }

    /** In water upstream drops the boost to 1.20. */
    @GameTest(template = "empty")
    public static void theBoostIsSmallerInWater(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, ForgeweaveBlocks.BROWNSTONE_SMOOTH.block().get());
        helper.setBlock(pos.above(), Blocks.WATER);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, pos.above());
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(zombie.isInWater(), "the zombie should be standing in water");
            assertBoost(helper, zombie, ForgeweaveBlocks.BROWNSTONE_SMOOTH.block().get(), pos, BrownstoneBlock.WATER_BOOST);
            zombie.discard();
            helper.succeed();
        });
    }

    /** Plain stone next to it does nothing, so the boost really is brownstone's. */
    @GameTest(template = "empty")
    public static void stoneDoesNotSpeedAnyoneUp(GameTestHelper helper) {
        assertBoost(helper, Blocks.STONE, new BlockPos(1, 1, 1), 1.0);
        helper.succeed();
    }

    /** {@code rough_bricks.json}: sandstone above, below and between 2 redstone makes 3 rough brownstone. */
    @GameTest(template = "empty")
    public static void sandstoneAndRedstoneCraftRoughBrownstone(GameTestHelper helper) {
        ItemStack sandstone = new ItemStack(Items.SANDSTONE);
        ItemStack redstone = new ItemStack(Items.REDSTONE);
        CraftingInput input = CraftingInput.of(3, 3, List.of(
                ItemStack.EMPTY, sandstone, ItemStack.EMPTY,
                redstone, new ItemStack(Items.RED_SANDSTONE), redstone,
                ItemStack.EMPTY, new ItemStack(Items.CUT_SANDSTONE), ItemStack.EMPTY));
        assertCrafts(helper, input, ForgeweaveBlocks.BROWNSTONE_ROUGH.block().get(), 3);
        helper.succeed();
    }

    /** {@code paver_default.json}: one smooth brownstone turns into one paver. */
    @GameTest(template = "empty")
    public static void smoothBrownstoneCraftsIntoAPaver(GameTestHelper helper) {
        CraftingInput input = CraftingInput.of(1, 1, List.of(new ItemStack(ForgeweaveBlocks.BROWNSTONE_SMOOTH.block().get())));
        assertCrafts(helper, input, ForgeweaveBlocks.BROWNSTONE_PAVER.block().get(), 1);
        helper.succeed();
    }

    /** {@code addSmelting(rough, smooth, 0.1f)} and {@code addSmelting(brick, brick_cracked, 0.1f)}. */
    @GameTest(template = "empty")
    public static void smeltingGivesSmoothAndCrackedBrownstone(GameTestHelper helper) {
        assertSmelts(helper, ForgeweaveBlocks.BROWNSTONE_ROUGH.block().get(), ForgeweaveBlocks.BROWNSTONE_SMOOTH.block().get());
        assertSmelts(helper, ForgeweaveBlocks.BROWNSTONE_BRICKS.block().get(), ForgeweaveBlocks.BROWNSTONE_CRACKED_BRICKS.block().get());
        helper.succeed();
    }

    private static void assertBoost(GameTestHelper helper, Block block, BlockPos pos, double expected) {
        helper.setBlock(pos, block);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, pos.above());
        assertBoost(helper, zombie, block, pos, expected);
        zombie.discard();
    }

    private static void assertBoost(GameTestHelper helper, Zombie zombie, Block block, BlockPos pos, double expected) {
        zombie.setDeltaMovement(MOTION);
        block.stepOn(helper.getLevel(), helper.absolutePos(pos), helper.getBlockState(pos), zombie);
        Vec3 motion = zombie.getDeltaMovement();
        Vec3 want = MOTION.multiply(expected, 1.0, expected);
        helper.assertTrue(motion.distanceTo(want) < 1.0E-9,
                "expected " + block + " to turn " + MOTION + " into " + want + ", got " + motion);
    }

    private static void assertCrafts(GameTestHelper helper, CraftingInput input, ItemLike result, int count) {
        ServerLevel level = helper.getLevel();
        ItemStack crafted = level.getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, input, level)
                .map(match -> match.value().assemble(input, level.registryAccess()))
                .orElse(ItemStack.EMPTY);
        helper.assertTrue(crafted.is(result.asItem()) && crafted.getCount() == count,
                "expected " + count + " " + result + ", got " + crafted);
    }

    private static void assertSmelts(GameTestHelper helper, ItemLike from, ItemLike to) {
        ServerLevel level = helper.getLevel();
        SingleRecipeInput input = new SingleRecipeInput(new ItemStack(from));
        ItemStack smelted = level.getRecipeManager()
                .getRecipeFor(RecipeType.SMELTING, input, level)
                .map(match -> match.value().assemble(input, level.registryAccess()))
                .orElse(ItemStack.EMPTY);
        helper.assertTrue(smelted.is(to.asItem()), "expected smelting " + from + " to give " + to + ", got " + smelted);
    }
}
