package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.cow.MushroomCow;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.common.ItemAbilities;
import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.PunjiBlock;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * The kama's block shearing and the small gadgets (upstream 1.12's {@code Kama#breakBlock},
 * {@code BlockStoneTorch}, {@code BlockStoneLadder}, {@code BlockWoodRail}, {@code BlockPunji}).
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class SmallGadgetGameTests {

    // ------------------------------------------------------------------------------- kama

    /**
     * Upstream's kama shears what it breaks: leaves, cobweb, vines and grass drop themselves, through
     * the {@code SHEARS_DIG} ability NeoForge's loot tables check.
     */
    @GameTest(template = "empty")
    public static void kamaShearsLeavesCobwebVinesAndGrass(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack kama = kama(helper, player);
        helper.assertTrue(kama.canPerformAction(ItemAbilities.SHEARS_DIG), "a kama must shear blocks");

        BlockPos pos = new BlockPos(3, 1, 3);
        for (Block block : List.of(Blocks.OAK_LEAVES, Blocks.COBWEB, Blocks.VINE, Blocks.SHORT_GRASS)) {
            helper.setBlock(pos, block);
            BlockPos abs = helper.absolutePos(pos);
            List<ItemStack> drops = Block.getDrops(helper.getBlockState(pos), helper.getLevel(), abs, null, player, kama);
            helper.assertTrue(drops.stream().anyMatch(stack -> stack.is(block.asItem())),
                    block + " broken with a kama must drop itself, dropped " + drops);
        }
        helper.succeed();
    }

    /** The kama digs upstream's effective_materials fast: web, vine, gourd and cactus. */
    @GameTest(template = "empty")
    public static void kamaDigsItsEffectiveBlocksFast(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Tool tool = kama(helper, player).get(DataComponents.TOOL);
        helper.assertTrue(tool != null, "an assembled kama must carry a tool component");
        for (Block block : List.of(Blocks.COBWEB, Blocks.VINE, Blocks.PUMPKIN, Blocks.MELON, Blocks.CACTUS,
                Blocks.OAK_LEAVES)) {
            helper.assertTrue(tool.getMiningSpeed(block.defaultBlockState()) > 1.0F,
                    "a kama must dig " + block + " above the default speed");
        }
        helper.assertTrue(tool.isCorrectForDrops(Blocks.COBWEB.defaultBlockState()),
                "a kama must be the correct tool for cobweb");
        helper.assertTrue(tool.getMiningSpeed(Blocks.STONE.defaultBlockState()) == 1.0F,
                "a kama must not dig stone fast");
        helper.succeed();
    }

    /** Upstream's shearEntity reaches mooshrooms too, not only sheep. */
    @GameTest(template = "empty")
    public static void kamaShearsAMooshroom(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack kama = kama(helper, player);
        player.setItemInHand(InteractionHand.MAIN_HAND, kama);
        helper.setBlock(new BlockPos(2, 0, 2), Blocks.GRASS_BLOCK);
        MushroomCow mooshroom = helper.spawn(EntityTypes.MOOSHROOM, new BlockPos(2, 1, 2));
        InteractionResult result = kama.getItem().interactLivingEntity(kama, player, mooshroom, InteractionHand.MAIN_HAND);
        helper.assertTrue(result.consumesAction(), "a kama must shear a mooshroom, got " + result);
        helper.succeedWhen(() -> helper.assertTrue(mooshroom.isRemoved(), "a sheared mooshroom turns into a cow"));
    }

    private static ItemStack kama(GameTestHelper helper, Player player) {
        return ToolAssembly.assemble(helper, player, new BlockPos(1, 1, 1),
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_KAMA.get()), List.of("wood", "stone", "stone"));
    }

    // ------------------------------------------------------------------------------- punji

    /** Upstream's contact damage: 3 cactus damage and Slowness II for 1 second. */
    @GameTest(template = "empty")
    public static void punjiSticksHurtAndSlowWhatWalksIntoThem(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 2, 2);
        helper.setBlock(pos.below(), Blocks.STONE);
        helper.setBlock(pos, ForgeweaveBlocks.PUNJI_STICKS.get());
        Pig pig = helper.spawn(EntityTypes.PIG, pos);
        float max = pig.getMaxHealth();
        helper.succeedWhen(() -> {
            helper.assertTrue(pig.getHealth() <= max - PunjiBlock.BASE_DAMAGE,
                    "punji sticks must deal at least 3 damage, pig at " + pig.getHealth());
            helper.assertTrue(pig.hasEffect(MobEffects.SLOWNESS), "punji sticks must slow");
            helper.assertTrue(pig.getEffect(MobEffects.SLOWNESS).getAmplifier() == PunjiBlock.SLOWNESS_AMPLIFIER,
                    "punji slowness must be Slowness II");
        });
    }

    /** Clicked faces: the sticks point away from the block they sit on, and fall off without it. */
    @GameTest(template = "empty")
    public static void punjiSticksStickToFloorsAndWallsAndDropWithoutSupport(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos wall = new BlockPos(3, 2, 3);
        helper.setBlock(wall, Blocks.STONE);

        BlockPos onWall = place(helper, player, ForgeweaveItems.PUNJI_STICKS.get(), wall, Direction.NORTH);
        helper.assertBlockProperty(onWall, PunjiBlock.FACING, Direction.SOUTH);
        BlockPos onTop = place(helper, player, ForgeweaveItems.PUNJI_STICKS.get(), wall, Direction.UP);
        helper.assertBlockProperty(onTop, PunjiBlock.FACING, Direction.DOWN);

        helper.setBlock(wall, Blocks.AIR);
        helper.assertBlockNotPresent(ForgeweaveBlocks.PUNJI_STICKS.get(), onWall);
        helper.assertBlockNotPresent(ForgeweaveBlocks.PUNJI_STICKS.get(), onTop);
        helper.succeed();
    }

    /** Neighbours on the same face join with an extra stick, side by side and corner to corner. */
    @GameTest(template = "empty")
    public static void punjiSticksConnectToNeighboursOnTheSameFace(GameTestHelper helper) {
        for (int x = 1; x <= 3; x++) {
            for (int z = 1; z <= 3; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        BlockPos a = new BlockPos(2, 2, 3);
        helper.setBlock(a, ForgeweaveBlocks.PUNJI_STICKS.get());
        // On the floor the model's north is north and its west is west (PunjiBlock#sides).
        helper.setBlock(a.north(), ForgeweaveBlocks.PUNJI_STICKS.get());
        helper.assertBlockProperty(a, PunjiBlock.NORTH, true);
        helper.setBlock(a.west(), ForgeweaveBlocks.PUNJI_STICKS.get());
        helper.assertBlockProperty(a, PunjiBlock.EAST, true);
        // The corner neighbour is not a side neighbour, so vanilla never tells `a` about it.
        BlockPos corner = a.north().east();
        helper.setBlock(corner, ForgeweaveBlocks.PUNJI_STICKS.get());
        helper.assertBlockProperty(a, PunjiBlock.NORTHWEST, true);
        helper.setBlock(corner, Blocks.AIR);
        helper.assertBlockProperty(a, PunjiBlock.NORTHWEST, false);
        helper.succeed();
    }

    // ------------------------------------------------------------------------------- torch, ladder

    @GameTest(template = "empty")
    public static void stoneTorchStandsOnFloorsAndHangsOnWalls(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos wall = new BlockPos(3, 2, 3);
        helper.setBlock(wall, Blocks.STONE);

        BlockPos standing = place(helper, player, ForgeweaveItems.STONE_TORCH.get(), wall, Direction.UP);
        helper.assertBlockPresent(ForgeweaveBlocks.STONE_TORCH.get(), standing);
        BlockPos hanging = place(helper, player, ForgeweaveItems.STONE_TORCH.get(), wall, Direction.NORTH);
        helper.assertBlockPresent(ForgeweaveBlocks.STONE_WALL_TORCH.get(), hanging);
        helper.assertBlockProperty(hanging, WallTorchBlock.FACING, Direction.NORTH);
        helper.assertTrue(helper.getBlockState(standing).getLightEmission() == 14, "a stone torch lights 14");

        // Both drop the one stone torch item.
        ServerLevel level = helper.getLevel();
        List<ItemStack> drops = Block.getDrops(helper.getBlockState(hanging), level, helper.absolutePos(hanging), null, null, ItemStack.EMPTY);
        helper.assertTrue(drops.size() == 1 && drops.get(0).is(ForgeweaveItems.STONE_TORCH.get()),
                "a stone wall torch must drop a stone torch, dropped " + drops);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void stoneLadderHangsOnWallsAndIsClimbable(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos wall = new BlockPos(3, 2, 3);
        helper.setBlock(wall, Blocks.STONE);
        BlockPos ladder = place(helper, player, ForgeweaveItems.STONE_LADDER.get(), wall, Direction.NORTH);
        helper.assertBlockPresent(ForgeweaveBlocks.STONE_LADDER.get(), ladder);
        helper.assertBlockProperty(ladder, LadderBlock.FACING, Direction.NORTH);
        helper.assertTrue(helper.getBlockState(ladder).is(net.minecraft.tags.BlockTags.CLIMBABLE),
                "a stone ladder must be climbable");
        helper.succeed();
    }

    // ------------------------------------------------------------------------------- rail

    /** A wooden rail is a full vanilla rail: it curves and slopes, and carts ride it. */
    @GameTest(template = "empty")
    public static void woodenRailCurvesAndCarriesACart(GameTestHelper helper) {
        for (int x = 1; x <= 4; x++) {
            for (int z = 1; z <= 4; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        Block rail = ForgeweaveBlocks.WOODEN_RAIL.get();
        BlockPos corner = new BlockPos(2, 2, 2);
        helper.setBlock(corner.south(), rail);
        helper.setBlock(corner.east(), rail);
        helper.setBlock(corner, rail);
        BlockState state = helper.getBlockState(corner);
        helper.assertTrue(BaseRailBlock.isRail(state), "a wooden rail must be a rail");
        helper.assertTrue(state.getValue(RailBlock.SHAPE) == RailShape.SOUTH_EAST,
                "a wooden rail between two others must curve, got " + state.getValue(RailBlock.SHAPE));

        var cart = helper.spawn(EntityTypes.MINECART, corner.east());
        cart.setDeltaMovement(0, 0, 0);
        helper.succeedWhen(() -> helper.assertTrue(
                BaseRailBlock.isRail(helper.getLevel().getBlockState(cart.blockPosition())),
                "a minecart on a wooden rail must stay on it"));
    }

    /** Uses {@code item} on {@code face} of {@code against}; returns where the block went. */
    private static BlockPos place(GameTestHelper helper, Player player, Item item, BlockPos against, Direction face) {
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
        BlockPos abs = helper.absolutePos(against);
        Vec3 hit = Vec3.atCenterOf(abs).relative(face, 0.5);
        InteractionResult result = item.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(hit, face, abs, false)));
        helper.assertTrue(result.consumesAction(), "placing " + item + " on " + face + " must succeed, got " + result);
        return against.relative(face);
    }
}
