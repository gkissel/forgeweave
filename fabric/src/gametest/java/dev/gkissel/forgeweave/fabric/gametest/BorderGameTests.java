package dev.gkissel.forgeweave.fabric.gametest;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorageUtil;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import team.reborn.energy.api.EnergyStorage;

import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;

/**
 * What other Fabric mods find when they reach into our blocks. An ingot of molten metal is worth an ingot on
 * both sides: 144 mB here, a ninth of a bucket there.
 */
public final class BorderGameTests {
    private static final BlockPos TANK = new BlockPos(1, 1, 1);

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void anIngotStaysAnIngot(GameTestHelper helper) {
        FluidVariant iron = FluidVariant.of(ForgeweaveFluids.IRON.still().get());
        SearedTankBlockEntity tank = tank(helper);
        Storage<FluidVariant> outside = outside(helper);

        moves(helper, "an ingot in", FluidConstants.INGOT, insert(outside, iron, FluidConstants.INGOT));
        holds(helper, tank, 144);
        moves(helper, "an ingot and a bit in", FluidConstants.INGOT, insert(outside, iron, FluidConstants.INGOT + 124));
        holds(helper, tank, 288);
        moves(helper, "an ingot out", FluidConstants.INGOT, extract(outside, iron, FluidConstants.INGOT));
        holds(helper, tank, 144);
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void otherFluidsCrossByVolume(GameTestHelper helper) {
        SearedTankBlockEntity tank = tank(helper);
        moves(helper, "a bucket of lava in", FluidConstants.BUCKET,
                insert(outside(helper), FluidVariant.of(Fluids.LAVA), FluidConstants.BUCKET));
        holds(helper, tank, 1000);
        helper.succeed();
    }

    /** A bucket is 1000 mB to the player whatever is in it, and gains nothing on the way through a tank. */
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void aBucketOfMetalIsStillAThousand(GameTestHelper helper) {
        SearedTankBlockEntity tank = tank(helper);
        Storage<FluidVariant> outside = outside(helper);
        Fluid iron = ForgeweaveFluids.IRON.still().get();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack full = new ItemStack(ForgeweaveFluids.IRON.bucket().get());

        player.setItemInHand(InteractionHand.MAIN_HAND, full.copy());
        helper.assertTrue(FluidStorageUtil.interactWithFluidStorage(outside, player, InteractionHand.MAIN_HAND), "emptied nothing");
        holds(helper, tank, 1000);
        helper.assertTrue(player.getMainHandItem().is(Items.BUCKET), "left " + player.getMainHandItem());

        moves(helper, "ten ingots more in", 10 * FluidConstants.INGOT, insert(outside, FluidVariant.of(iron), 10 * FluidConstants.INGOT));
        helper.assertTrue(FluidStorageUtil.interactWithFluidStorage(outside, player, InteractionHand.MAIN_HAND), "filled nothing");
        holds(helper, tank, 1440);
        helper.assertTrue(ItemStack.isSameItem(player.getMainHandItem(), full), "filled into " + player.getMainHandItem());
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void energyGoesIntoTheEnergizedTank(GameTestHelper helper) {
        helper.setBlock(TANK, ForgeweaveBlocks.ENERGIZED_TANK.get());
        EnergyStorage energy = EnergyStorage.SIDED.find(helper.getLevel(), helper.absolutePos(TANK), Direction.UP);
        helper.assertTrue(energy != null, "no energy storage");
        try (Transaction transaction = Transaction.openOuter()) {
            helper.assertTrue(energy.insert(100, transaction) == 100, "took no energy");
            transaction.commit();
        }
        helper.assertTrue(energy.getAmount() == 100, "holds " + energy.getAmount());
        helper.succeed();
    }

    private static SearedTankBlockEntity tank(GameTestHelper helper) {
        helper.setBlock(TANK, ForgeweaveBlocks.SEARED_TANK.get());
        return helper.getBlockEntity(TANK);
    }

    private static Storage<FluidVariant> outside(GameTestHelper helper) {
        return FluidStorage.SIDED.find(helper.getLevel(), helper.absolutePos(TANK), Direction.UP);
    }

    private static long insert(Storage<FluidVariant> storage, FluidVariant fluid, long amount) {
        try (Transaction transaction = Transaction.openOuter()) {
            long moved = storage.insert(fluid, amount, transaction);
            transaction.commit();
            return moved;
        }
    }

    private static long extract(Storage<FluidVariant> storage, FluidVariant fluid, long amount) {
        try (Transaction transaction = Transaction.openOuter()) {
            long moved = storage.extract(fluid, amount, transaction);
            transaction.commit();
            return moved;
        }
    }

    private static void moves(GameTestHelper helper, String what, long expected, long moved) {
        helper.assertTrue(moved == expected, what + ": expected " + expected + " droplets, moved " + moved);
    }

    private static void holds(GameTestHelper helper, SearedTankBlockEntity tank, int expected) {
        int held = tank.tank().getFluidAmount();
        helper.assertTrue(held == expected, "expected " + expected + " mB in the tank, found " + held);
    }
}
