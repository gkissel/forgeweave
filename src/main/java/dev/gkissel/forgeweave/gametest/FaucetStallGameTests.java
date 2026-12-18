package dev.gkissel.forgeweave.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.FaucetBlock;
import dev.gkissel.forgeweave.block.FaucetBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedChannelBlock;
import dev.gkissel.forgeweave.block.SearedChannelBlockEntity;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;

/**
 * What a faucet does when the block below stops taking fluid halfway through a transaction: it stops
 * pouring, tells clients so, and the fluid it was holding goes back to the source. Playtest report:
 * pouring over a core to upgrade it left the stream drawn forever, because the upgraded core refused
 * the rest of the transaction and the faucet retried it every tick.
 *
 * <p>Each test adds up every millibucket in the rig, so a fix that voids or copies fluid fails too.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class FaucetStallGameTests {
    private static final BlockPos SOURCE = new BlockPos(1, 3, 1);
    private static final BlockPos FAUCET = new BlockPos(2, 3, 1);
    private static final BlockPos TARGET = new BlockPos(2, 2, 1);

    private static final BlockPos CORE_FAUCET = SmelteryGameTests.CORE_POS.above();
    private static final BlockPos CORE_SOURCE = CORE_FAUCET.south();

    /** Enough steps to be mid-transaction, and the settling time after the target changes its mind. */
    private static final int MID_POUR_TICKS = 5;
    private static final int SETTLE_TICKS = 10;

    /** The reported bug: 500 mB is not a whole number of 144 mB transactions. */
    @GameTest(template = "smeltery", timeoutTicks = 600)
    public static void upgradingAStandardCoreEndsThePour(GameTestHelper helper) {
        assertUpgradeEndsThePour(helper, ForgeweaveBlocks.STANDARD_CORE.get(), ForgeweaveBlocks.NETHER_CORE.get(),
                ForgeweaveFluids.BLAZING_BLOOD.still().get(), 500, false);
    }

    @GameTest(template = "smeltery", timeoutTicks = 800)
    public static void upgradingANetherCoreEndsThePour(GameTestHelper helper) {
        assertUpgradeEndsThePour(helper, ForgeweaveBlocks.NETHER_CORE.get(), ForgeweaveBlocks.END_CORE.get(),
                ForgeweaveFluids.DRAGON_BREATH.still().get(), 1000, false);
    }

    @GameTest(template = "smeltery", timeoutTicks = 1000)
    public static void upgradingAnEndCoreEndsThePour(GameTestHelper helper) {
        assertUpgradeEndsThePour(helper, ForgeweaveBlocks.END_CORE.get(), ForgeweaveBlocks.DEEP_CORE.get(),
                ForgeweaveFluids.DEEP_BLOOD.still().get(), 2000, false);
    }

    /** A lever left on must not keep the stream alive either: the faucet waits, but shows nothing. */
    @GameTest(template = "smeltery", timeoutTicks = 600)
    public static void aPoweredFaucetOverAnUpgradedCoreShowsNoStream(GameTestHelper helper) {
        assertUpgradeEndsThePour(helper, ForgeweaveBlocks.STANDARD_CORE.get(), ForgeweaveBlocks.NETHER_CORE.get(),
                ForgeweaveFluids.BLAZING_BLOOD.still().get(), 500, true);
    }

    /** Something else fills the tank below while the faucet is pouring into it. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aTargetThatFillsUpMidPourSendsTheRestBack(GameTestHelper helper) {
        SearedTankBlockEntity source = tankRig(helper, 1000);
        SearedTankBlockEntity target = helper.getBlockEntity(TARGET, SearedTankBlockEntity.class);
        FaucetBlockEntity faucet = faucet(helper, FAUCET);
        faucet.activate();
        int[] added = new int[1];

        helper.startSequence()
                .thenIdle(MID_POUR_TICKS)
                .thenExecute(() -> {
                    assertStream(helper, faucet, true);
                    added[0] = target.tank().fill(new FluidStack(Fluids.LAVA, SearedTankBlockEntity.CAPACITY),
                            IFluidHandler.FluidAction.EXECUTE);
                })
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    assertStream(helper, faucet, false);
                    helper.assertTrue(faucet.buffered().isEmpty(), "expected the faucet to have handed its fluid back");
                    helper.assertValueEqual(source.tank().getFluidAmount() + target.tank().getFluidAmount(),
                            1000 + added[0], "lava in the rig");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void breakingTheTargetMidPourSendsTheRestBack(GameTestHelper helper) {
        SearedTankBlockEntity source = tankRig(helper, 1000);
        SearedTankBlockEntity target = helper.getBlockEntity(TARGET, SearedTankBlockEntity.class);
        FaucetBlockEntity faucet = faucet(helper, FAUCET);
        faucet.activate();

        helper.startSequence()
                .thenIdle(MID_POUR_TICKS)
                .thenExecute(() -> helper.setBlock(TARGET, Blocks.AIR))
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    assertStream(helper, faucet, false);
                    helper.assertValueEqual(source.tank().getFluidAmount() + target.tank().getFluidAmount(), 1000,
                            "lava left in the source plus what the broken tank had taken");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void breakingTheFaucetMidPourSendsTheRestBack(GameTestHelper helper) {
        SearedTankBlockEntity source = tankRig(helper, 1000);
        SearedTankBlockEntity target = helper.getBlockEntity(TARGET, SearedTankBlockEntity.class);
        faucet(helper, FAUCET).activate();

        helper.startSequence()
                .thenIdle(MID_POUR_TICKS)
                .thenExecute(() -> {
                    helper.setBlock(FAUCET, Blocks.AIR);
                    helper.assertValueEqual(source.tank().getFluidAmount() + target.tank().getFluidAmount(), 1000,
                            "lava in both tanks after the faucet broke");
                })
                .thenSucceed();
    }

    /** With the source gone, the transaction already in flight still lands, and then the faucet stops. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void breakingTheSourceMidPourFinishesTheTransaction(GameTestHelper helper) {
        tankRig(helper, 1000);
        SearedTankBlockEntity target = helper.getBlockEntity(TARGET, SearedTankBlockEntity.class);
        FaucetBlockEntity faucet = faucet(helper, FAUCET);
        faucet.activate();

        helper.startSequence()
                .thenIdle(MID_POUR_TICKS)
                .thenExecute(() -> helper.setBlock(SOURCE, Blocks.AIR))
                .thenWaitUntil(() -> helper.assertFalse(faucet.isPouring(), "expected the pour to end"))
                .thenExecute(() -> {
                    assertStream(helper, faucet, false);
                    helper.assertValueEqual(target.tank().getFluidAmount(), FaucetBlockEntity.TRANSACTION_AMOUNT,
                            "lava that reached the target");
                })
                .thenSucceed();
    }

    /**
     * Neither end takes the fluid: the faucet keeps it, draws nothing, survives a reload that way, and
     * pours it out on the next click once there is room.
     */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void aFaucetHoldsFluidNeitherEndWillTake(GameTestHelper helper) {
        tankRig(helper, 1000);
        SearedTankBlockEntity target = helper.getBlockEntity(TARGET, SearedTankBlockEntity.class);
        FaucetBlockEntity faucet = faucet(helper, FAUCET);
        faucet.activate();
        int[] held = new int[1];

        helper.startSequence()
                .thenIdle(MID_POUR_TICKS)
                .thenExecute(() -> {
                    helper.setBlock(SOURCE, Blocks.AIR);
                    held[0] = faucet.buffered().getAmount();
                    helper.assertTrue(held[0] > 0, "expected to catch the faucet mid-transaction");
                    target.tank().fill(new FluidStack(Fluids.LAVA, SearedTankBlockEntity.CAPACITY),
                            IFluidHandler.FluidAction.EXECUTE);
                })
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    assertStream(helper, faucet, false);
                    helper.assertValueEqual(faucet.buffered().getAmount(), held[0], "lava still held by the faucet");
                    target.tank().setFluid(FluidStack.EMPTY);
                    faucet.activate();
                    assertStream(helper, faucet, true);
                })
                .thenWaitUntil(() -> helper.assertFalse(faucet.isPouring(), "expected the held fluid to drain"))
                .thenExecute(() -> helper.assertValueEqual(target.tank().getFluidAmount(), held[0],
                        "held lava that reached the target"))
                .thenSucceed();
    }

    /** The channel's own streams end too, on the side that was fed and on the one that poured. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aChannelStopsDrawingItsStreamsWhenTheFlowEnds(GameTestHelper helper) {
        tankRig(helper, 288);
        BlockPos floor = TARGET.below();
        helper.setBlock(floor, ForgeweaveBlocks.SEARED_TANK.get());
        helper.setBlock(TARGET, ForgeweaveBlocks.SEARED_CHANNEL.get().defaultBlockState()
                .setValue(SearedChannelBlock.DOWN, true));
        SearedTankBlockEntity end = helper.getBlockEntity(floor, SearedTankBlockEntity.class);
        SearedChannelBlockEntity channel = helper.getBlockEntity(TARGET, SearedChannelBlockEntity.class);
        FaucetBlockEntity faucet = faucet(helper, FAUCET);
        faucet.activate();

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(channel.isFlowing(Direction.DOWN), "expected the channel to flow"))
                .thenWaitUntil(() -> helper.assertValueEqual(end.tank().getFluidAmount(), 288, "lava at the end of the run"))
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    assertStream(helper, faucet, false);
                    SearedChannelBlockEntity client = new SearedChannelBlockEntity(channel.getBlockPos(), channel.getBlockState());
                    GameTestCompat.load(client, channel.getUpdateTag(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
                    helper.assertFalse(client.isFlowing(Direction.DOWN), "expected clients to see no channel stream");
                    helper.assertTrue(client.fluid().isEmpty(), "expected clients to see an empty channel");
                })
                .thenSucceed();
    }

    private static void assertUpgradeEndsThePour(GameTestHelper helper, net.minecraft.world.level.block.Block from,
            net.minecraft.world.level.block.Block to, Fluid fluid, int cost, boolean powered) {
        SmelteryGameTests.buildWalls(helper, 1, 1, 1);
        SmelteryGameTests.placeCore(helper, from);
        helper.setBlock(CORE_SOURCE, ForgeweaveBlocks.SEARED_TANK.get());
        SearedTankBlockEntity source = helper.getBlockEntity(CORE_SOURCE, SearedTankBlockEntity.class);
        int supplied = source.tank().fill(new FluidStack(fluid, SearedTankBlockEntity.CAPACITY),
                IFluidHandler.FluidAction.EXECUTE);
        helper.setBlock(CORE_FAUCET, ForgeweaveBlocks.FAUCET.get().defaultBlockState()
                .setValue(FaucetBlock.FACING, Direction.SOUTH));
        FaucetBlockEntity faucet = faucet(helper, CORE_FAUCET);
        if (powered) {
            helper.setBlock(CORE_FAUCET.above(), Blocks.REDSTONE_BLOCK);
        } else {
            faucet.activate();
        }

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(helper.getBlockState(SmelteryGameTests.CORE_POS).is(to),
                        "expected the pour to upgrade the core"))
                .thenIdle(SETTLE_TICKS)
                .thenExecute(() -> {
                    assertStream(helper, faucet, false);
                    helper.assertTrue(faucet.buffered().isEmpty(), "expected nothing left in the faucet");
                    helper.assertValueEqual(supplied - source.tank().getFluidAmount(), cost, "mB the upgrade cost");
                })
                .thenSucceed();
    }

    private static SearedTankBlockEntity tankRig(GameTestHelper helper, int amount) {
        helper.setBlock(SOURCE, ForgeweaveBlocks.SEARED_TANK.get());
        helper.setBlock(TARGET, ForgeweaveBlocks.SEARED_TANK.get());
        helper.setBlock(FAUCET, ForgeweaveBlocks.FAUCET.get().defaultBlockState()
                .setValue(FaucetBlock.FACING, Direction.WEST));
        SearedTankBlockEntity source = helper.getBlockEntity(SOURCE, SearedTankBlockEntity.class);
        source.tank().fill(new FluidStack(Fluids.LAVA, amount), IFluidHandler.FluidAction.EXECUTE);
        return source;
    }

    private static FaucetBlockEntity faucet(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockEntity(pos, FaucetBlockEntity.class);
    }

    /** Asserts the server's answer and the one a client reaches from the update tag alone. */
    private static void assertStream(GameTestHelper helper, FaucetBlockEntity faucet, boolean expected) {
        var registries = helper.getLevel().registryAccess();
        FaucetBlockEntity client = new FaucetBlockEntity(faucet.getBlockPos(), faucet.getBlockState());
        GameTestCompat.load(client, faucet.getUpdateTag(registries), registries);
        helper.assertValueEqual(faucet.isPouring(), expected, "faucet pouring on the server");
        helper.assertValueEqual(client.isPouring(), expected, "faucet stream drawn on clients");
    }
}
