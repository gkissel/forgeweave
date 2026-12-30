package dev.gkissel.forgeweave.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedFurnaceBlockEntity;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryControllerBlock;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;

/** {@link SmelteryControllerBlock#HEATING}: a formed core and furnace only burn while they pay for heat. */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class CoreFireGameTests {
    private static final BlockPos CORE = SmelteryGameTests.CORE_POS;

    @GameTest(template = "smeltery", timeoutTicks = 1200)
    public static void theStandardCoreBurnsOnlyWhileItHeats(GameTestHelper helper) {
        burnsOnlyWhileItHeats(helper, ForgeweaveBlocks.STANDARD_CORE.get());
    }

    @GameTest(template = "smeltery", timeoutTicks = 1200)
    public static void theDeepCoreBurnsOnlyWhileItHeats(GameTestHelper helper) {
        burnsOnlyWhileItHeats(helper, ForgeweaveBlocks.DEEP_CORE.get());
    }

    private static void burnsOnlyWhileItHeats(GameTestHelper helper, Block block) {
        SmelteryGameTests.buildWalls(helper, 1, 1, 2);
        fillWithLava(helper);
        SmelteryGameTests.placeCore(helper, block);
        SmelteryControllerBlockEntity core = helper.getBlockEntity(CORE, SmelteryControllerBlockEntity.class);

        helper.startSequence()
                .thenIdle(60)
                .thenExecute(() -> helper.assertBlockProperty(CORE, SmelteryControllerBlock.ACTIVE, true))
                .thenExecute(() -> helper.assertBlockProperty(CORE, SmelteryControllerBlock.HEATING, false))
                .thenExecute(() -> helper.assertTrue(core.insertForMelting(new ItemStack(Items.RAW_COPPER)).isEmpty(), "the ore goes in"))
                .thenWaitUntil(() -> helper.assertBlockProperty(CORE, SmelteryControllerBlock.HEATING, true))
                .thenWaitUntil(() -> helper.assertBlockProperty(CORE, SmelteryControllerBlock.HEATING, false))
                .thenExecute(() -> helper.assertTrue(core.meltingItems().stream().allMatch(ItemStack::isEmpty), "it burns until the ore is molten"))
                .thenExecute(() -> helper.assertBlockProperty(CORE, SmelteryControllerBlock.ACTIVE, true))
                .thenSucceed();
    }

    /** Overdrive burns the same: the fire tells that heat is paid for, whichever source pays. */
    @GameTest(template = "smeltery", timeoutTicks = 1200)
    public static void anOverdrivenTankLightsTheCoreOnlyWhileItPays(GameTestHelper helper) {
        SmelteryControllerBlockEntity core = EnergizedTankGameTests.energizedSmeltery(helper, Fluids.LAVA, EnergizedTankGameTests.FULL);
        EnergizedTankGameTests.tank(helper, EnergizedTankGameTests.TANK_A).toggleOverdrive();

        helper.startSequence()
                .thenIdle(60)
                .thenExecute(() -> assertHeating(helper, core, false))
                .thenExecute(() -> core.insertForMelting(new ItemStack(Items.RAW_COPPER)))
                .thenWaitUntil(() -> assertHeating(helper, core, true))
                .thenWaitUntil(() -> assertHeating(helper, core, false))
                .thenSucceed();
    }

    /** The fire is no signal: a smeltery or furnace that starts and stops must not set off the observers beside it. */
    @GameTest(template = "smeltery", timeoutTicks = 1200)
    public static void noObserverSeesTheCoresFire(GameTestHelper helper) {
        SmelteryGameTests.buildWalls(helper, 1, 1, 2);
        fillWithLava(helper);
        SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        SmelteryControllerBlockEntity core = helper.getBlockEntity(CORE, SmelteryControllerBlockEntity.class);
        noObserverSeesTheFire(helper, () -> core.insertForMelting(new ItemStack(Items.RAW_COPPER)));
    }

    @GameTest(template = "smeltery", timeoutTicks = 1200)
    public static void noObserverSeesTheFurnacesFire(GameTestHelper helper) {
        SearedFurnaceBlockEntity furnace = SearedFurnaceGameTests.lavaFuelledFurnace(helper);
        noObserverSeesTheFire(helper, () -> furnace.container().setItem(0, new ItemStack(Items.COBBLESTONE)));
    }

    /** An observer under the core, at floor level, where a smeltery and a furnace take any block. */
    private static void noObserverSeesTheFire(GameTestHelper helper, Runnable start) {
        BlockPos watcher = CORE.below();
        helper.setBlock(watcher, Blocks.OBSERVER.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
        BlockPos at = helper.absolutePos(watcher);
        boolean[] seen = new boolean[1];
        boolean[] watching = new boolean[1];
        helper.onEachTick(() -> seen[0] |= watching[0] && (helper.getLevel().getBlockTicks().hasScheduledTick(at, Blocks.OBSERVER)
                || helper.getBlockState(watcher).getValue(BlockStateProperties.POWERED)));
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> watching[0] = true)
                .thenExecute(start)
                .thenWaitUntil(() -> helper.assertBlockProperty(CORE, SmelteryControllerBlock.HEATING, true))
                .thenExecute(() -> helper.assertBlockProperty(CORE, SmelteryControllerBlock.ACTIVE, true))
                .thenWaitUntil(() -> helper.assertBlockProperty(CORE, SmelteryControllerBlock.HEATING, false))
                .thenIdle(5)
                .thenExecute(() -> helper.assertFalse(seen[0], "an observer saw the fire go on or off"))
                .thenExecute(() -> helper.setBlock(CORE, helper.getBlockState(CORE).setValue(SmelteryControllerBlock.ACTIVE, false)))
                .thenExecute(() -> helper.assertTrue(helper.getLevel().getBlockTicks().hasScheduledTick(at, Blocks.OBSERVER),
                        "an observer sees any other change, or this test proves nothing"))
                .thenSucceed();
    }

    /** The last of the hot fuel burns blue to the end, though nothing hot is left in the tank by then. */
    @GameTest(template = "smeltery", timeoutTicks = 2400)
    public static void aBlueFireThatRunsOutOfFuelEndsBlue(GameTestHelper helper) {
        SmelteryGameTests.buildWalls(helper, 1, 1, 2);
        helper.getBlockEntity(SmelteryGameTests.TANK_POS, SearedTankBlockEntity.class).tank()
                .fill(new FluidStack(ForgeweaveFluids.MOLTEN_MAGMA.still().get(), 5), IFluidHandler.FluidAction.EXECUTE);
        SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.NETHER_CORE.get());
        SmelteryControllerBlockEntity core = helper.getBlockEntity(CORE, SmelteryControllerBlockEntity.class);
        core.insertForMelting(new ItemStack(Items.IRON_BLOCK));
        int[] burned = new int[1];
        boolean[] orange = new boolean[1];
        helper.onEachTick(() -> {
            if (helper.getBlockState(CORE).getValue(SmelteryControllerBlock.HEATING)) {
                burned[0]++;
                orange[0] |= !helper.getBlockState(CORE).getValue(SmelteryControllerBlock.HOT);
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertBlockProperty(CORE, SmelteryControllerBlock.HEATING, true))
                .thenWaitUntil(() -> helper.assertBlockProperty(CORE, SmelteryControllerBlock.HEATING, false))
                .thenExecute(() -> helper.assertValueEqual(core.currentTemperature(), 0, "the fuel ran out"))
                .thenExecute(() -> helper.assertTrue(burned[0] > 0 && !orange[0], "the fire was orange before it went out"))
                .thenWaitUntil(() -> helper.assertBlockProperty(CORE, SmelteryControllerBlock.HOT, false))
                .thenSucceed();
    }

    /** Pouring the next tier over a core that heats does not put its fire out. */
    @GameTest(template = "smeltery", timeoutTicks = 400)
    public static void aCoreThatTakesANewTierBurnsOn(GameTestHelper helper) {
        SmelteryGameTests.buildWalls(helper, 1, 1, 2);
        fillWithLava(helper);
        SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        SmelteryControllerBlockEntity core = helper.getBlockEntity(CORE, SmelteryControllerBlockEntity.class);
        core.insertForMelting(new ItemStack(Items.IRON_BLOCK));

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertBlockProperty(CORE, SmelteryControllerBlock.HEATING, true))
                .thenExecute(() -> core.transformHandler().fill(new FluidStack(ForgeweaveFluids.BLAZING_BLOOD.still().get(), 500), IFluidHandler.FluidAction.EXECUTE))
                .thenExecute(() -> helper.assertBlockPresent(ForgeweaveBlocks.NETHER_CORE.get(), CORE))
                .thenExecute(() -> helper.assertBlockProperty(CORE, SmelteryControllerBlock.HEATING, true))
                .thenSucceed();
    }

    /** A core whose smeltery breaks while it heats goes dark at once. */
    @GameTest(template = "smeltery", timeoutTicks = 400)
    public static void aBrokenSmelteryDoesNotBurn(GameTestHelper helper) {
        SmelteryGameTests.buildWalls(helper, 1, 1, 2);
        fillWithLava(helper);
        SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        SmelteryControllerBlockEntity core = helper.getBlockEntity(CORE, SmelteryControllerBlockEntity.class);
        core.insertForMelting(new ItemStack(Items.RAW_COPPER));

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertBlockProperty(CORE, SmelteryControllerBlock.HEATING, true))
                .thenExecute(() -> helper.destroyBlock(SmelteryGameTests.TANK_POS))
                .thenExecute(core::updateStructure)
                .thenExecute(() -> helper.assertBlockProperty(CORE, SmelteryControllerBlock.HEATING, false))
                .thenSucceed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 1200)
    public static void theFurnaceBurnsOnlyWhileItHeats(GameTestHelper helper) {
        SearedFurnaceBlockEntity furnace = SearedFurnaceGameTests.lavaFuelledFurnace(helper);

        helper.startSequence()
                .thenIdle(60)
                .thenExecute(() -> helper.assertBlockProperty(CORE, SmelteryControllerBlock.ACTIVE, true))
                .thenExecute(() -> helper.assertBlockProperty(CORE, SmelteryControllerBlock.HEATING, false))
                .thenExecute(() -> furnace.container().setItem(0, new ItemStack(Items.COBBLESTONE)))
                .thenWaitUntil(() -> helper.assertBlockProperty(CORE, SmelteryControllerBlock.HEATING, true))
                .thenWaitUntil(() -> helper.assertBlockProperty(CORE, SmelteryControllerBlock.HEATING, false))
                .thenExecute(() -> helper.assertTrue(furnace.container().getItem(0).is(Items.STONE), "it burns until the stone is done"))
                .thenSucceed();
    }

    private static void assertHeating(GameTestHelper helper, SmelteryControllerBlockEntity core, boolean heating) {
        helper.assertValueEqual(core.getBlockState().getValue(SmelteryControllerBlock.HEATING), heating, "a core that burns");
    }

    private static void fillWithLava(GameTestHelper helper) {
        helper.getBlockEntity(SmelteryGameTests.TANK_POS, SearedTankBlockEntity.class).tank()
                .fill(new FluidStack(Fluids.LAVA, SearedTankBlockEntity.CAPACITY), IFluidHandler.FluidAction.EXECUTE);
    }
}
