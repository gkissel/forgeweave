package dev.gkissel.forgeweave.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.EnergizedTankBlock;
import dev.gkissel.forgeweave.block.FaucetBlock;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedChannelBlock;
import dev.gkissel.forgeweave.block.SearedChannelBlock.ChannelConnection;
import dev.gkissel.forgeweave.block.SearedTier;
import dev.gkissel.forgeweave.block.SmelteryCore;

/**
 * The blocks that take their {@link SearedTier} from a neighbour: a faucet from the block it hangs
 * on and a channel from the block that feeds it. Also covers the energized tank, which joins the
 * core's own wave.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class SearedTierFollowerGameTests {
    private static final BlockPos WALL = new BlockPos(6, 4, 2);
    private static final BlockPos FAUCET = WALL.south();
    private static final BlockPos CHANNEL = FAUCET.below();

    @GameTest(template = "smeltery")
    public static void aFaucetIsPlacedInItsWallsTier(GameTestHelper helper) {
        setDrain(helper, SmelteryCore.END);
        BlockState placed = placementState(helper);
        assertTier(helper, placed, SmelteryCore.END, "a faucet placed on an End drain");

        helper.setBlock(WALL, Blocks.STONE);
        assertTier(helper, placementState(helper), SmelteryCore.STANDARD, "a faucet placed on stone");
        helper.succeed();
    }

    @GameTest(template = "smeltery")
    public static void aFaucetFollowsItsWallAndOnlyItsWall(GameTestHelper helper) {
        setDrain(helper, SmelteryCore.STANDARD);
        helper.setBlock(FAUCET, faucet());
        setDrain(helper, SmelteryCore.NETHER);
        assertTier(helper, FAUCET, SmelteryCore.NETHER);

        helper.setBlock(FAUCET.east(), tiered(ForgeweaveBlocks.SEARED_BRICKS.get(), SmelteryCore.DEEP));
        assertTier(helper, FAUCET, SmelteryCore.NETHER);

        helper.setBlock(WALL, Blocks.AIR);
        assertTier(helper, FAUCET, SmelteryCore.STANDARD);
        helper.succeed();
    }

    /** The real thing: a higher core flips the shell, and what hangs on the shell goes with it. */
    @GameTest(template = "smeltery", timeoutTicks = 200)
    public static void theCoresWaveReachesTheTankTheFaucetAndTheChannels(GameTestHelper helper) {
        SmelteryGameTests.buildWalls(helper, 3, 3, 2);
        BlockPos drain = new BlockPos(4, 3, 2);
        BlockPos energized = new BlockPos(3, 3, 0);
        BlockPos faucet = drain.east();
        BlockPos channel = faucet.below();
        helper.setBlock(drain, ForgeweaveBlocks.SEARED_DRAIN.get());
        helper.setBlock(energized, ForgeweaveBlocks.ENERGIZED_TANK.get().defaultBlockState()
                .setValue(EnergizedTankBlock.OVERDRIVE, true));
        helper.setBlock(faucet, faucet().setValue(FaucetBlock.FACING, Direction.WEST));
        helper.setBlock(channel, channel().setValue(SearedChannelBlock.EAST, ChannelConnection.OUT));
        helper.setBlock(channel.east(), channel().setValue(SearedChannelBlock.WEST, ChannelConnection.IN));
        SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.DEEP_CORE.get());

        helper.startSequence()
                .thenWaitUntil(() -> {
                    for (BlockPos pos : new BlockPos[] {drain, energized, faucet, channel, channel.east()}) {
                        assertTier(helper, pos, SmelteryCore.DEEP);
                    }
                })
                .thenExecute(() -> helper.assertTrue(
                        helper.getBlockState(energized).getValue(EnergizedTankBlock.OVERDRIVE),
                        "expected the overdrive button to stay pressed through the wave"))
                .thenSucceed();
    }

    /** The tier is part of the saved state, and a state saved before it existed loads as standard. */
    @GameTest(template = "smeltery")
    public static void theTierSurvivesAReloadAndDefaultsInOldWorlds(GameTestHelper helper) {
        for (Block block : new Block[] {ForgeweaveBlocks.FAUCET.get(), ForgeweaveBlocks.ENERGIZED_TANK.get(),
                ForgeweaveBlocks.SEARED_CHANNEL.get()}) {
            CompoundTag saved = NbtUtils.writeBlockState(tiered(block, SmelteryCore.NETHER));
            assertTier(helper, load(helper, saved), SmelteryCore.NETHER, block + " after a reload");
            saved.getCompoundOrEmpty(StateHolder.PROPERTIES_TAG).remove(SearedTier.TIER.getName());
            assertTier(helper, load(helper, saved), SmelteryCore.STANDARD, block + " from an old world");
        }
        helper.succeed();
    }

    /** An old world's faucet can sit on a wall that is already tiered, so no update is coming. */
    @GameTest(template = "smeltery")
    public static void usingAStaleFaucetCatchesItUp(GameTestHelper helper) {
        setDrain(helper, SmelteryCore.NETHER);
        helper.setBlock(CHANNEL, channel());
        helper.getLevel().setBlock(helper.absolutePos(FAUCET), faucet(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        assertTier(helper, FAUCET, SmelteryCore.STANDARD);

        helper.useBlock(FAUCET);

        assertTier(helper, FAUCET, SmelteryCore.NETHER);
        assertTier(helper, CHANNEL, SmelteryCore.NETHER);
        helper.succeed();
    }

    /** Four channels feeding each other in a circle settle on the faucet's tier at once and stay there. */
    @GameTest(template = "smeltery")
    public static void aRingOfChannelsSettles(GameTestHelper helper) {
        setDrain(helper, SmelteryCore.STANDARD);
        helper.setBlock(FAUCET, faucet());
        BlockPos[] ring = {CHANNEL, CHANNEL.east(), CHANNEL.east().south(), CHANNEL.south()};
        Direction[] flow = {Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.NORTH};
        for (int i = 0; i < ring.length; i++) {
            helper.setBlock(ring[i], channel()
                    .setValue(SearedChannelBlock.SIDES.get(flow[i]), ChannelConnection.OUT)
                    .setValue(SearedChannelBlock.SIDES.get(flow[(i + 3) % 4].getOpposite()), ChannelConnection.IN));
        }
        for (SmelteryCore tier : new SmelteryCore[] {SmelteryCore.NETHER, SmelteryCore.END, SmelteryCore.STANDARD, SmelteryCore.DEEP}) {
            setDrain(helper, tier);
            for (BlockPos pos : ring) {
                assertTier(helper, pos, tier);
            }
        }
        // Cut off, the ring feeds itself: it must come to rest, whatever tier it rests on.
        helper.setBlock(FAUCET, Blocks.AIR);
        BlockState[] rested = new BlockState[ring.length];
        for (int i = 0; i < ring.length; i++) {
            rested[i] = helper.getBlockState(ring[i]);
        }
        helper.startSequence().thenIdle(5).thenExecute(() -> {
            for (int i = 0; i < ring.length; i++) {
                helper.assertTrue(helper.getBlockState(ring[i]) == rested[i], "expected the ring to have settled");
            }
        }).thenSucceed();
    }

    /** Shutting the arm that feeds a channel takes it back to standard. */
    @GameTest(template = "smeltery")
    public static void aChannelWithNoFeedIsStandard(GameTestHelper helper) {
        setDrain(helper, SmelteryCore.END);
        helper.setBlock(FAUCET, faucet());
        helper.setBlock(CHANNEL, channel().setValue(SearedChannelBlock.EAST, ChannelConnection.OUT));
        helper.setBlock(CHANNEL.east(), channel().setValue(SearedChannelBlock.WEST, ChannelConnection.IN));
        setDrain(helper, SmelteryCore.NETHER);
        assertTier(helper, CHANNEL.east(), SmelteryCore.NETHER);

        helper.setBlock(CHANNEL, Blocks.AIR);
        assertTier(helper, CHANNEL.east(), SmelteryCore.STANDARD);
        helper.succeed();
    }

    private static void setDrain(GameTestHelper helper, SmelteryCore tier) {
        helper.setBlock(WALL, tiered(ForgeweaveBlocks.SEARED_DRAIN.get(), tier));
    }

    private static BlockState tiered(Block block, SmelteryCore tier) {
        return block.defaultBlockState().setValue(SearedTier.TIER, tier);
    }

    private static BlockState faucet() {
        return ForgeweaveBlocks.FAUCET.get().defaultBlockState().setValue(FaucetBlock.FACING, Direction.NORTH);
    }

    private static BlockState channel() {
        return ForgeweaveBlocks.SEARED_CHANNEL.get().defaultBlockState();
    }

    private static BlockState load(GameTestHelper helper, CompoundTag saved) {
        return NbtUtils.readBlockState(helper.getLevel().holderLookup(Registries.BLOCK), saved);
    }

    /** What clicking the south face of {@link #WALL} with a faucet would place. */
    private static BlockState placementState(GameTestHelper helper) {
        BlockPos wall = helper.absolutePos(WALL);
        return ForgeweaveBlocks.FAUCET.get().getStateForPlacement(new BlockPlaceContext(
                helper.makeMockPlayer(GameType.SURVIVAL), InteractionHand.MAIN_HAND,
                new ItemStack(ForgeweaveBlocks.FAUCET.get()),
                new BlockHitResult(Vec3.atCenterOf(wall).add(0, 0, 0.5), Direction.SOUTH, wall, false)));
    }

    private static void assertTier(GameTestHelper helper, BlockPos pos, SmelteryCore tier) {
        assertTier(helper, helper.getBlockState(pos), tier, "block at " + pos);
    }

    private static void assertTier(GameTestHelper helper, BlockState state, SmelteryCore tier, String what) {
        helper.assertTrue(state.hasProperty(SearedTier.TIER), "expected a tier on " + what);
        helper.assertValueEqual(state.getValue(SearedTier.TIER), tier, "tier of " + what);
    }
}
