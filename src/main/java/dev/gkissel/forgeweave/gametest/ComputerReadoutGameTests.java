package dev.gkissel.forgeweave.gametest;

import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import dev.gkissel.forgeweave.block.TransferBridge;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.CastingBlockEntity;
import dev.gkissel.forgeweave.block.FaucetBlock;
import dev.gkissel.forgeweave.block.FaucetBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.compat.computercraft.ComputerReadouts;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;

/**
 * What a CC:Tweaked computer is told, without CC:Tweaked: {@link ComputerReadouts} is the half of the
 * integration that names no CC type. That this server loads at all is the other check, since the
 * registration half must never be classloaded here. Real Lua on a real computer is
 * {@code scripts/compat}'s {@code g14} pack.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ComputerReadoutGameTests {
    private static final BlockPos TANK = new BlockPos(1, 3, 1);
    private static final BlockPos FAUCET = new BlockPos(2, 3, 1);
    private static final BlockPos CASTING = new BlockPos(2, 2, 1);

    @GameTest(template = "smeltery")
    public static void anUnformedCoreAnswersNothingButItsTier(GameTestHelper helper) {
        SmelteryControllerBlockEntity core =
                helper.getBlockEntity(SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.NETHER_CORE.get()), SmelteryControllerBlockEntity.class);

        assertUnformed(helper, core);
        helper.assertValueEqual(ComputerReadouts.tier(core), "nether", "an unformed core's tier");
        helper.succeed();
    }

    @GameTest(template = "smeltery")
    public static void aFormedCoreReportsItsSizeFuelAndMeltInTankOrder(GameTestHelper helper) {
        SmelteryControllerBlockEntity core = fuelledSmeltery(helper);
        core.tank().fill(new FluidStack(ForgeweaveFluids.IRON.still().get(), 288), IFluidHandler.FluidAction.EXECUTE);
        core.tank().fill(new FluidStack(Fluids.LAVA, 100), IFluidHandler.FluidAction.EXECUTE);

        helper.assertTrue(ComputerReadouts.isFormed(core), "expected the core to form: " + core.lastResult().getString());
        helper.assertValueEqual(ComputerReadouts.size(core), Map.<String, Object>of("width", 1, "depth", 1, "height", 2,
                "capacity", 2 * SmelteryControllerBlockEntity.CAPACITY_PER_BLOCK), "the smeltery's size");
        helper.assertValueEqual(ComputerReadouts.fuel(core), Map.<String, Object>of("name", "minecraft:lava",
                "amount", SearedTankBlockEntity.CAPACITY, "temperature", core.currentTemperature()), "the fuel");
        Map<String, Object> iron = Map.of("name", "forgeweave:molten_iron", "amount", 288);
        Map<String, Object> lava = Map.of("name", "minecraft:lava", "amount", 100);
        helper.assertValueEqual(ComputerReadouts.fluids(core), List.of(iron, lava), "the melt, bottom first");
        core.selectDrainFluid(1);
        helper.assertValueEqual(ComputerReadouts.fluids(core), List.of(lava, iron), "the melt after picking the lava");
        helper.succeed();
    }

    @GameTest(template = "smeltery", timeoutTicks = 200)
    public static void aMeltingItemReportsItsSlotAndProgress(GameTestHelper helper) {
        SmelteryControllerBlockEntity core = fuelledSmeltery(helper);
        core.insertForMelting(new ItemStack(Items.IRON_INGOT));

        helper.assertValueEqual(ComputerReadouts.items(core).get(1), Map.<String, Object>of("name", "minecraft:iron_ingot",
                "count", 1, "progress", 0.0, "stalled", false), "a fresh ingot in slot 1");
        helper.succeedWhen(() -> {
            Map<String, Object> item = ComputerReadouts.items(core).get(1);
            double progress = item == null ? -1 : (double) item.get("progress");
            helper.assertTrue(progress > 0 && progress < 1, "expected the ingot to be part melted, got " + progress);
        });
    }

    /** A computer can call in on a core broken in the same tick; that must not rescan, let alone place it back. */
    @GameTest(template = "smeltery")
    public static void aRemovedCoreAnswersAsUnformedAndStaysGone(GameTestHelper helper) {
        SmelteryControllerBlockEntity core = fuelledSmeltery(helper);
        helper.assertTrue(ComputerReadouts.isFormed(core), "expected the core to form");
        helper.setBlock(SmelteryGameTests.CORE_POS, Blocks.AIR);

        helper.runAfterDelay(40, () -> {
            assertUnformed(helper, core);
            helper.assertBlockPresent(Blocks.AIR, SmelteryGameTests.CORE_POS);
            helper.succeed();
        });
    }

    @GameTest(template = "smeltery", timeoutTicks = 400)
    public static void aFaucetPoursOnceAndTheTableReportsItsCooling(GameTestHelper helper) {
        helper.setBlock(TANK, ForgeweaveBlocks.SEARED_TANK.get());
        helper.getBlockEntity(TANK, SearedTankBlockEntity.class).tank()
                .fill(new FluidStack(ForgeweaveFluids.IRON.still().get(), 1000), IFluidHandler.FluidAction.EXECUTE);
        helper.setBlock(CASTING, ForgeweaveBlocks.CASTING_TABLE.get());
        helper.setBlock(FAUCET, ForgeweaveBlocks.FAUCET.get().defaultBlockState().setValue(FaucetBlock.FACING, Direction.WEST));
        FaucetBlockEntity faucet = helper.getBlockEntity(FAUCET, FaucetBlockEntity.class);
        CastingBlockEntity table = helper.getBlockEntity(CASTING, CastingBlockEntity.class);

        helper.assertFalse(ComputerReadouts.pour(faucet), "nothing to pour into, so pour reports false");
        helper.assertFalse(ComputerReadouts.stop(faucet), "an idle faucet has nothing to stop");
        TransferBridge.itemsAt(helper.getLevel(), helper.absolutePos(CASTING), null)
                .insertItem(0, new ItemStack(Items.BUCKET), false);
        helper.assertTrue(ComputerReadouts.pour(faucet), "expected the pour to start");
        helper.assertTrue(ComputerReadouts.pour(faucet), "a second pour call leaves it running");
        helper.assertTrue(ComputerReadouts.coolingProgress(table) == null, "a half-poured table is not cooling");

        // A bucket takes 1000 mB over several transactions, so a second pour() acting as a stop would
        // leave the table short and never cooling.
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(ComputerReadouts.coolingProgress(table) != null,
                        "expected the full table to cool"))
                .thenExecute(() -> helper.assertTrue(ComputerReadouts.coolingProgress(table) <= 1, "progress is a fraction"))
                .thenWaitUntil(() -> helper.assertFalse(ComputerReadouts.isPouring(faucet), "expected the pour to end"))
                .thenSucceed();
    }

    private static SmelteryControllerBlockEntity fuelledSmeltery(GameTestHelper helper) {
        SmelteryGameTests.buildWalls(helper, 1, 1, 2);
        helper.getBlockEntity(SmelteryGameTests.TANK_POS, SearedTankBlockEntity.class).tank()
                .fill(new FluidStack(Fluids.LAVA, SearedTankBlockEntity.CAPACITY), IFluidHandler.FluidAction.EXECUTE);
        return helper.getBlockEntity(SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.STANDARD_CORE.get()), SmelteryControllerBlockEntity.class);
    }

    private static void assertUnformed(GameTestHelper helper, SmelteryControllerBlockEntity core) {
        helper.assertFalse(ComputerReadouts.isFormed(core), "expected the core to be unformed");
        helper.assertTrue(ComputerReadouts.size(core) == null && ComputerReadouts.fuel(core) == null
                && ComputerReadouts.fluids(core) == null && ComputerReadouts.items(core) == null,
                "expected an unformed core to answer null");
    }
}
