package dev.gkissel.forgeweave.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedFurnaceBlockEntity;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryControllerBlock;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;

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
        SmelteryControllerBlockEntity core = helper.getBlockEntity(CORE);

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

    /** A core whose smeltery breaks while it heats goes dark at once. */
    @GameTest(template = "smeltery", timeoutTicks = 400)
    public static void aBrokenSmelteryDoesNotBurn(GameTestHelper helper) {
        SmelteryGameTests.buildWalls(helper, 1, 1, 2);
        fillWithLava(helper);
        SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.STANDARD_CORE.get());
        SmelteryControllerBlockEntity core = helper.getBlockEntity(CORE);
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
        helper.<SearedTankBlockEntity>getBlockEntity(SmelteryGameTests.TANK_POS).tank()
                .fill(new FluidStack(Fluids.LAVA, SearedTankBlockEntity.CAPACITY), IFluidHandler.FluidAction.EXECUTE);
    }
}
