package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedLook;
import dev.gkissel.forgeweave.block.SearedTier;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;

/**
 * Smelteries of different tiers that share plain wall blocks (issue #1686). The one formed first gives the
 * blocks its tier and the others leave them alone, so nothing in the walls changes once the tiers have
 * spread. When that one breaks or gets a new core, the next one takes the blocks over.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class SharedSmelteryWallGameTests {
    /** Longer than a scan and the longest spread together, so every wall has its final tier. */
    private static final int SPREAD = 150;
    /** Five scans. */
    private static final int WATCHED = 100;

    /** A 3x3 smeltery, two blocks high inside, whose walls start at {@code x} and {@code z}. */
    private record Site(int x, int z, BlockPos core, Direction facing, BlockPos tank) {}

    /** Its east wall is the west wall of {@link #EAST}, and its south wall the north wall of {@link #SOUTH}. */
    private static final Site WEST = new Site(0, 0, new BlockPos(0, 2, 1), Direction.WEST, new BlockPos(1, 2, 0));
    private static final Site EAST = new Site(4, 0, new BlockPos(8, 2, 1), Direction.EAST, new BlockPos(7, 2, 0));
    private static final Site SOUTH = new Site(0, 4, new BlockPos(0, 2, 6), Direction.WEST, new BlockPos(1, 2, 8));

    @GameTest(template = "smeltery", timeoutTicks = 800)
    public static void aSharedWallKeepsTheTierOfTheSmelteryFormedFirst(GameTestHelper helper) {
        build(helper, WEST, EAST);
        BlockPos kept = new BlockPos(4, 2, 2);
        helper.setBlock(kept, ForgeweaveBlocks.SEARED_BRICKS.get().defaultBlockState().setValue(SearedTier.LOOK, SearedLook.KEPT_DEEP));
        form(helper, WEST, ForgeweaveBlocks.NETHER_CORE.get());
        form(helper, EAST, ForgeweaveBlocks.END_CORE.get());

        settlesAndStays(helper, () -> {
            assertWall(helper, WEST, EAST, SmelteryCore.NETHER);
            assertOwnWalls(helper, EAST, SmelteryCore.END);
            helper.assertValueEqual(helper.getBlockState(kept).getValue(SearedTier.LOOK), SearedLook.KEPT_DEEP, "a look a player crafted");
        }).thenSucceed();
    }

    /** The same pair the other way round, so the order decides and not where the cores stand. */
    @GameTest(template = "smeltery", timeoutTicks = 800)
    public static void theOrderDecidesAndNotThePosition(GameTestHelper helper) {
        build(helper, WEST, EAST);
        form(helper, EAST, ForgeweaveBlocks.END_CORE.get());

        onceItTicks(helper)
                .thenIdle(SPREAD)
                .thenExecute(() -> form(helper, WEST, ForgeweaveBlocks.STANDARD_CORE.get()))
                .thenIdle(SPREAD / 2)
                .thenExecute(() -> {
                    assertWall(helper, WEST, EAST, SmelteryCore.END);
                    // Too far from both cores to tell them, and a new brick looks like the Standard Core's own.
                    helper.setBlock(new BlockPos(4, 3, 3), ForgeweaveBlocks.SEARED_GLASS.get());
                })
                .thenIdle(SPREAD / 2)
                .thenExecute(() -> {
                    assertWall(helper, WEST, EAST, SmelteryCore.END);
                    assertOwnWalls(helper, WEST, SmelteryCore.STANDARD);
                })
                .thenSucceed();
    }

    /** Three tiers around one corner column: each wall goes to the older of its two, the column to the oldest. */
    @GameTest(template = "smeltery", timeoutTicks = 800)
    public static void threeSmelteriesAroundOneCornerSettle(GameTestHelper helper) {
        build(helper, WEST, EAST, SOUTH);
        form(helper, SOUTH, ForgeweaveBlocks.DEEP_CORE.get());
        form(helper, EAST, ForgeweaveBlocks.END_CORE.get());
        form(helper, WEST, ForgeweaveBlocks.NETHER_CORE.get());

        settlesAndStays(helper, () -> {
            // The three formed in one tick, so the position decides: x and z both lowest for WEST.
            assertWall(helper, WEST, EAST, SmelteryCore.NETHER);
            assertWall(helper, WEST, SOUTH, SmelteryCore.NETHER);
            for (int y = 2; y <= 3; y++) {
                assertTier(helper, new BlockPos(4, y, 4), SmelteryCore.NETHER);
            }
            assertOwnWalls(helper, EAST, SmelteryCore.END);
            assertOwnWalls(helper, SOUTH, SmelteryCore.DEEP);
        }).thenSucceed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 1200)
    public static void theOtherSmelteryTakesTheWallWhenTheFirstBreaks(GameTestHelper helper) {
        BlockPos hole = new BlockPos(2, 3, 0);
        build(helper, WEST, EAST);
        form(helper, WEST, ForgeweaveBlocks.NETHER_CORE.get());
        form(helper, EAST, ForgeweaveBlocks.END_CORE.get());

        settlesAndStays(helper, () -> assertWall(helper, WEST, EAST, SmelteryCore.NETHER))
                // One layer of the west smeltery goes, so it is still formed and still the older one.
                .thenExecute(() -> helper.setBlock(hole, Blocks.AIR))
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(core(helper, WEST).isFormed(), "a smeltery that lost its top layer is still formed");
                    helper.setBlock(hole.below(), Blocks.AIR);
                })
                .thenIdle(SPREAD)
                .thenExecute(() -> {
                    helper.assertTrue(!core(helper, WEST).isFormed(), "expected the hole to break the west smeltery");
                    assertWall(helper, WEST, EAST, SmelteryCore.END);
                    helper.setBlock(hole, ForgeweaveBlocks.SEARED_BRICKS.get());
                    helper.setBlock(hole.below(), ForgeweaveBlocks.SEARED_BRICKS.get());
                })
                .thenIdle(SPREAD)
                .thenExecute(() -> {
                    helper.assertTrue(core(helper, WEST).isFormed(), "expected the repaired smeltery to form again");
                    assertWall(helper, WEST, EAST, SmelteryCore.END);
                })
                .thenSucceed();
    }

    /** Gone without the block's own events, the way another mod or a command may take it. */
    @GameTest(template = "smeltery", timeoutTicks = 1000)
    public static void theOtherSmelteryTakesTheWallWhenTheFirstCoreIsGone(GameTestHelper helper) {
        build(helper, WEST, EAST);
        form(helper, WEST, ForgeweaveBlocks.NETHER_CORE.get());
        form(helper, EAST, ForgeweaveBlocks.END_CORE.get());

        settlesAndStays(helper, () -> assertWall(helper, WEST, EAST, SmelteryCore.NETHER))
                .thenExecute(() -> helper.getLevel().setBlock(helper.absolutePos(WEST.core()), Blocks.AIR.defaultBlockState(),
                        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE))
                .thenIdle(SPREAD)
                .thenExecute(() -> assertWall(helper, WEST, EAST, SmelteryCore.END))
                .thenSucceed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 1000)
    public static void theOtherSmelteryTakesTheWallWhenTheFirstChangesTier(GameTestHelper helper) {
        build(helper, WEST, EAST);
        form(helper, WEST, ForgeweaveBlocks.NETHER_CORE.get());
        form(helper, EAST, ForgeweaveBlocks.DEEP_CORE.get());

        settlesAndStays(helper, () -> assertWall(helper, WEST, EAST, SmelteryCore.NETHER))
                .thenExecute(() -> {
                    core(helper, WEST).transformHandler().fill(new FluidStack(ForgeweaveFluids.DRAGON_BREATH.still().get(), 1000),
                            IFluidHandler.FluidAction.EXECUTE);
                    helper.assertTrue(helper.getBlockState(WEST.core()).is(ForgeweaveBlocks.END_CORE.get()), "expected an End Core");
                })
                .thenIdle(SPREAD)
                .thenExecute(() -> {
                    assertWall(helper, WEST, EAST, SmelteryCore.DEEP);
                    assertOwnWalls(helper, WEST, SmelteryCore.END);
                })
                .thenSucceed();
    }

    /** Both cores are read from their saved data again, the younger one first, then the older one first. */
    @GameTest(template = "smeltery", timeoutTicks = 1200)
    public static void aSharedWallStaysAfterAReloadInAnyOrder(GameTestHelper helper) {
        build(helper, WEST, EAST);
        form(helper, EAST, ForgeweaveBlocks.END_CORE.get());

        onceItTicks(helper)
                .thenIdle(5)
                .thenExecute(() -> form(helper, WEST, ForgeweaveBlocks.NETHER_CORE.get()))
                .thenIdle(SPREAD)
                .thenExecute(() -> {
                    assertWall(helper, WEST, EAST, SmelteryCore.END);
                    reload(helper, tag -> {}, WEST, EAST);
                    watch(helper);
                })
                .thenIdle(WATCHED + 10)
                .thenExecute(() -> {
                    reload(helper, tag -> {}, EAST, WEST);
                    watch(helper);
                })
                .thenIdle(WATCHED + 10)
                .thenExecute(() -> assertWall(helper, WEST, EAST, SmelteryCore.END))
                .thenSucceed();
    }

    /** Two smelteries saved before cores remembered when they formed: they settle too, whichever loads first. */
    @GameTest(template = "smeltery", timeoutTicks = 1200)
    public static void smelteriesFromAnOlderWorldSettle(GameTestHelper helper) {
        build(helper, WEST, EAST);
        form(helper, EAST, ForgeweaveBlocks.END_CORE.get());

        onceItTicks(helper)
                .thenIdle(5)
                .thenExecute(() -> form(helper, WEST, ForgeweaveBlocks.NETHER_CORE.get()))
                .thenIdle(SPREAD)
                .thenExecute(() -> reload(helper, tag -> tag.remove("formed_at"), EAST, WEST))
                .thenIdle(SPREAD)
                .thenExecute(() -> {
                    assertWall(helper, WEST, EAST, SmelteryCore.NETHER);
                    watch(helper);
                })
                .thenIdle(WATCHED + 10)
                .thenSucceed();
    }

    // ---------------------------------------------------------------- a neighbour that is not loaded

    /** The first block of a chunk far from every other test. The shared wall stands just before it. */
    private static final BlockPos BORDER = new BlockPos(12288, 64, 12290);
    private static final ChunkPos WEST_CHUNK = new ChunkPos(BORDER.west());
    private static final ChunkPos EAST_CHUNK = new ChunkPos(BORDER);

    /**
     * The older smeltery's core falls out of the loaded area while the younger one keeps scanning. The walls
     * are placed in their final tiers and nothing ticks out here, so a block waiting to flip is the sign that
     * the younger core tried to repaint it.
     */
    @GameTest(template = "empty", timeoutTicks = 800)
    public static void aSharedWallIsLeftAloneWhileTheOlderCoreIsNotLoaded(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // Radius 0 holds the chunk alone, see SmelteryScanGameTests.
        level.getChunkSource().addRegionTicket(TicketType.FORCED, WEST_CHUNK, 0, WEST_CHUNK);
        level.getChunkSource().addRegionTicket(TicketType.FORCED, EAST_CHUNK, 0, EAST_CHUNK);
        BlockPos westWalls = BORDER.offset(-5, 0, 0);
        BlockPos eastWalls = BORDER.offset(-1, 0, 0);
        placeWalls(level, westWalls, SmelteryCore.NETHER);
        placeWalls(level, eastWalls, SmelteryCore.END);
        level.setBlockAndUpdate(westWalls.offset(1, 1, 0), painted(ForgeweaveBlocks.SEARED_TANK.get(), SmelteryCore.NETHER));
        level.setBlockAndUpdate(eastWalls.offset(3, 1, 0), painted(ForgeweaveBlocks.SEARED_TANK.get(), SmelteryCore.END));
        BlockPos eastCore = eastWalls.offset(4, 1, 1);
        BlockPos westCore = westWalls.offset(0, 1, 1);
        level.setBlockAndUpdate(eastCore, facing(ForgeweaveBlocks.END_CORE.get(), Direction.EAST));

        helper.startSequence()
                .thenIdle(2)
                .thenExecute(() -> {
                    level.setBlockAndUpdate(westCore, facing(ForgeweaveBlocks.NETHER_CORE.get(), Direction.WEST));
                    helper.assertTrue(((SmelteryControllerBlockEntity) level.getBlockEntity(eastCore)).isFormed(), "expected the east smeltery to form");
                    helper.assertTrue(((SmelteryControllerBlockEntity) level.getBlockEntity(westCore)).isFormed(), "expected the west smeltery to form");
                    level.getChunkSource().removeRegionTicket(TicketType.FORCED, EAST_CHUNK, 0, EAST_CHUNK);
                })
                .thenWaitUntil(() -> helper.assertTrue(!level.hasChunkAt(eastCore), "waiting for the older core to unload"))
                .thenExecute(() -> {
                    scan(level, westCore);
                    assertNothingRepaints(helper, eastWalls);
                    level.getChunkSource().addRegionTicket(TicketType.FORCED, EAST_CHUNK, 0, EAST_CHUNK);
                })
                .thenWaitUntil(() -> helper.assertTrue(level.hasChunkAt(eastCore), "waiting for the older core to load again"))
                .thenExecute(() -> {
                    scan(level, westCore);
                    scan(level, eastCore);
                    scan(level, westCore);
                    assertNothingRepaints(helper, eastWalls);
                    level.getChunkSource().removeRegionTicket(TicketType.FORCED, WEST_CHUNK, 0, WEST_CHUNK);
                    level.getChunkSource().removeRegionTicket(TicketType.FORCED, EAST_CHUNK, 0, EAST_CHUNK);
                })
                .thenSucceed();
    }

    private static void scan(ServerLevel level, BlockPos core) {
        ((SmelteryControllerBlockEntity) level.getBlockEntity(core)).updateStructure();
    }

    private static void assertNothingRepaints(GameTestHelper helper, BlockPos eastWalls) {
        ServerLevel level = helper.getLevel();
        for (int y = 1; y <= 2; y++) {
            for (int z = 0; z <= 4; z++) {
                BlockPos shared = eastWalls.offset(0, y, z);
                BlockState state = level.getBlockState(shared);
                helper.assertValueEqual(SearedTier.tierOf(state), SmelteryCore.END, "tier at " + shared);
                helper.assertTrue(!level.getBlockTicks().hasScheduledTick(shared, state.getBlock()),
                        "a core repaints " + shared + ", which already has the tier of the older one");
            }
        }
    }

    private static void placeWalls(ServerLevel level, BlockPos corner, SmelteryCore tier) {
        BlockState brick = painted(ForgeweaveBlocks.SEARED_BRICKS.get(), tier);
        for (BlockPos pos : wallsAndFloor()) {
            level.setBlockAndUpdate(corner.offset(pos.getX(), pos.getY() - 1, pos.getZ()), brick);
        }
    }

    private static BlockState painted(Block block, SmelteryCore tier) {
        return SearedTier.withTier(block.defaultBlockState(), tier);
    }

    private static BlockState facing(Block core, Direction facing) {
        return core.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, facing);
    }

    // ---------------------------------------------------------------- building and watching

    /** The floor and walls of a 3x3x2 smeltery at 0, 1, 0, with its four corner columns. */
    private static List<BlockPos> wallsAndFloor() {
        List<BlockPos> blocks = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(0, 1, 0, 4, 3, 4)) {
            boolean inside = pos.getX() > 0 && pos.getX() < 4 && pos.getZ() > 0 && pos.getZ() < 4;
            if (inside == (pos.getY() == 1)) {
                blocks.add(pos.immutable());
            }
        }
        return blocks;
    }

    /** Every wall, floor and tank, with the cores left out for {@link #form}. */
    private static void build(GameTestHelper helper, Site... sites) {
        for (Site site : sites) {
            for (BlockPos pos : wallsAndFloor()) {
                helper.setBlock(pos.offset(site.x(), 0, site.z()), ForgeweaveBlocks.SEARED_BRICKS.get());
            }
        }
        for (Site site : sites) {
            helper.setBlock(site.tank(), ForgeweaveBlocks.SEARED_TANK.get());
        }
    }

    private static void form(GameTestHelper helper, Site site, Block core) {
        helper.setBlock(site.core(), facing(core, site.facing()));
        helper.assertTrue(core(helper, site).isFormed(), "expected the smeltery at " + site.core() + " to form: "
                + core(helper, site).lastResult().getString());
    }

    private static SmelteryControllerBlockEntity core(GameTestHelper helper, Site site) {
        return helper.getBlockEntity(site.core());
    }

    /**
     * Replaces the cores' block entities by ones read from their saved data, which then scan in the order given.
     * A chunk loads with all its block entities, so both are back before the first scan.
     */
    private static void reload(GameTestHelper helper, Consumer<CompoundTag> edit, Site... order) {
        ServerLevel level = helper.getLevel();
        Map<Site, CompoundTag> saved = new HashMap<>();
        for (Site site : order) {
            CompoundTag tag = core(helper, site).saveWithFullMetadata(level.registryAccess());
            edit.accept(tag);
            saved.put(site, tag);
            level.removeBlockEntity(helper.absolutePos(site.core()));
        }
        for (Site site : order) {
            level.setBlockEntity(BlockEntity.loadStatic(helper.absolutePos(site.core()), helper.getBlockState(site.core()),
                    saved.get(site), level.registryAccess()));
        }
        for (Site site : order) {
            core(helper, site).updateStructure();
        }
    }

    /** A sequence that starts once the walls can change their tier. */
    private static GameTestSequence onceItTicks(GameTestHelper helper) {
        return helper.startSequence().thenWaitUntil(() -> SmelteryGameTests.assertBlocksTick(helper, new BlockPos(8, 0, 8)));
    }

    /** Lets the tiers spread, checks them, and then lets nothing change for {@link #WATCHED} ticks. */
    private static GameTestSequence settlesAndStays(GameTestHelper helper, Runnable check) {
        return onceItTicks(helper)
                .thenIdle(SPREAD)
                .thenExecute(check)
                .thenExecute(() -> watch(helper))
                .thenIdle(WATCHED + 10)
                .thenExecute(check);
    }

    /** Fails the test if a block of the walls changes, or waits to, on any of the next {@link #WATCHED} ticks. */
    private static void watch(GameTestHelper helper) {
        Map<BlockPos, BlockState> before = new HashMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(0, 1, 0, 8, 3, 8)) {
            if (SearedTier.hasTier(helper.getBlockState(pos))) {
                before.put(pos.immutable(), helper.getBlockState(pos));
            }
        }
        for (int tick = 1; tick <= WATCHED; tick++) {
            helper.runAfterDelay(tick, () -> before.forEach((pos, state) -> {
                helper.assertTrue(helper.getBlockState(pos) == state, pos + " changed from " + state + " to " + helper.getBlockState(pos));
                helper.assertTrue(!helper.getLevel().getBlockTicks().hasScheduledTick(helper.absolutePos(pos), state.getBlock()),
                        pos + " waits to change its tier");
            }));
        }
    }

    /** Checks the plain wall two sites share, without the corner columns. */
    private static void assertWall(GameTestHelper helper, Site one, Site two, SmelteryCore tier) {
        for (int y = 2; y <= 3; y++) {
            for (int along = 1; along <= 3; along++) {
                BlockPos pos = one.x() != two.x() ? new BlockPos(4, y, one.z() + along) : new BlockPos(one.x() + along, y, 4);
                BlockState state = helper.getBlockState(pos);
                if (!state.getValue(SearedTier.LOOK).kept()) {
                    assertTier(helper, pos, tier);
                }
            }
        }
    }

    /** Checks the floor and the walls of {@code site} that no other site in these tests touches. */
    private static void assertOwnWalls(GameTestHelper helper, Site site, SmelteryCore tier) {
        for (BlockPos block : wallsAndFloor()) {
            BlockPos pos = block.offset(site.x(), 0, site.z());
            if (pos.getX() != 4 && pos.getZ() != 4 && !pos.equals(site.core())) {
                assertTier(helper, pos, tier);
            }
        }
    }

    private static void assertTier(GameTestHelper helper, BlockPos pos, SmelteryCore tier) {
        helper.assertValueEqual(SearedTier.tierOf(helper.getBlockState(pos)), tier, "tier at " + pos);
    }
}
