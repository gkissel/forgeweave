package dev.gkissel.forgeweave.gametest.addon;

import java.util.stream.IntStream;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** What a hopper or a pipe can do at a block, which is what {@code docs/addons.md} tells a worker to use as well. */
final class Pipes {

    static boolean reachItems(GameTestHelper helper, BlockPos pos, @Nullable Direction side) {
        return items(helper, pos, side) != null;
    }

    /** Puts in what fits and returns the rest. */
    static ItemStack put(GameTestHelper helper, BlockPos pos, ItemStack stack) {
        return ItemHandlerHelper.insertItem(items(helper, pos, null), stack, false);
    }

    /** Takes {@code count} of an item out of one slot, or nothing while there are fewer. */
    static ItemStack take(GameTestHelper helper, BlockPos pos, Item item, int count) {
        IItemHandler block = items(helper, pos, null);
        return IntStream.range(0, block.getSlots())
                .filter(slot -> block.getStackInSlot(slot).is(item) && block.extractItem(slot, count, true).getCount() == count)
                .mapToObj(slot -> block.extractItem(slot, count, false)).findFirst().orElse(ItemStack.EMPTY);
    }

    /** One of whatever comes out first. */
    static ItemStack takeAnything(GameTestHelper helper, BlockPos pos) {
        IItemHandler block = items(helper, pos, null);
        return IntStream.range(0, block.getSlots()).mapToObj(slot -> block.extractItem(slot, 1, false))
                .filter(stack -> !stack.isEmpty()).findFirst().orElse(ItemStack.EMPTY);
    }

    /** What lies in the first slot. */
    static ItemStack firstItem(GameTestHelper helper, BlockPos pos) {
        return items(helper, pos, null).getStackInSlot(0);
    }

    static int fill(GameTestHelper helper, BlockPos pos, FluidStack fluid) {
        return fluids(helper, pos).fill(fluid, IFluidHandler.FluidAction.EXECUTE);
    }

    /** The fluid that is listed first, which is also the one that comes out first. */
    static FluidStack firstFluid(GameTestHelper helper, BlockPos pos) {
        return fluids(helper, pos).getFluidInTank(0);
    }

    /** Fills an empty bucket. Returns nothing if there isn't a bucket of fluid to be had. */
    static ItemStack fillBucket(GameTestHelper helper, BlockPos pos) {
        return FluidUtil.tryFillContainer(new ItemStack(Items.BUCKET), fluids(helper, pos), FluidType.BUCKET_VOLUME, null, true)
                .getResult();
    }

    /** Empties a full bucket and returns the empty one, or nothing if the fluid doesn't fit. */
    static ItemStack emptyBucket(GameTestHelper helper, BlockPos pos, ItemStack bucket) {
        return FluidUtil.tryEmptyContainer(bucket, fluids(helper, pos), FluidType.BUCKET_VOLUME, null, true).getResult();
    }

    private static IItemHandler items(GameTestHelper helper, BlockPos pos, @Nullable Direction side) {
        return helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(pos), side);
    }

    private static IFluidHandler fluids(GameTestHelper helper, BlockPos pos) {
        return helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, helper.absolutePos(pos), null);
    }

    private Pipes() {}
}
