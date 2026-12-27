package dev.gkissel.forgeweave.gametest.addon;

import java.util.stream.IntStream;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/** What a hopper or a pipe can do at a block, which is what {@code docs/addons.md} tells a worker to use as well. */
final class Pipes {
    private static final int BUCKET = 1000;

    static boolean reachItems(GameTestHelper helper, BlockPos pos, @Nullable Direction side) {
        return items(helper, pos, side) != null;
    }

    /** Puts in what fits and returns the rest. */
    static ItemStack put(GameTestHelper helper, BlockPos pos, ItemStack stack) {
        if (stack.isEmpty()) {
            return stack;
        }
        try (Transaction move = Transaction.openRoot()) {
            int taken = items(helper, pos, null).insert(ItemResource.of(stack), stack.getCount(), move);
            move.commit();
            return stack.copyWithCount(stack.getCount() - taken);
        }
    }

    /** Takes {@code count} of an item out of one slot, or nothing while there are fewer. */
    static ItemStack take(GameTestHelper helper, BlockPos pos, Item item, int count) {
        ResourceHandler<ItemResource> block = items(helper, pos, null);
        return IntStream.range(0, block.size()).filter(slot -> block.getResource(slot).is(item))
                .mapToObj(slot -> takeFrom(block, slot, count)).filter(stack -> !stack.isEmpty()).findFirst().orElse(ItemStack.EMPTY);
    }

    /** One of whatever comes out first. */
    static ItemStack takeAnything(GameTestHelper helper, BlockPos pos) {
        ResourceHandler<ItemResource> block = items(helper, pos, null);
        return IntStream.range(0, block.size()).filter(slot -> !block.getResource(slot).isEmpty())
                .mapToObj(slot -> takeFrom(block, slot, 1)).filter(stack -> !stack.isEmpty()).findFirst().orElse(ItemStack.EMPTY);
    }

    private static ItemStack takeFrom(ResourceHandler<ItemResource> block, int slot, int count) {
        ItemResource there = block.getResource(slot);
        try (Transaction move = Transaction.openRoot()) {
            if (block.extract(slot, there, count, move) != count) {
                return ItemStack.EMPTY;
            }
            move.commit();
            return there.toStack(count);
        }
    }

    /** What lies in the first slot. */
    static ItemStack firstItem(GameTestHelper helper, BlockPos pos) {
        ResourceHandler<ItemResource> block = items(helper, pos, null);
        return block.getResource(0).toStack(block.getAmountAsInt(0));
    }

    static int fill(GameTestHelper helper, BlockPos pos, FluidStack fluid) {
        try (Transaction move = Transaction.openRoot()) {
            int filled = fluids(helper, pos).insert(FluidResource.of(fluid), fluid.getAmount(), move);
            move.commit();
            return filled;
        }
    }

    /** The fluid that is listed first, which is also the one that comes out first. */
    static FluidStack firstFluid(GameTestHelper helper, BlockPos pos) {
        ResourceHandler<FluidResource> block = fluids(helper, pos);
        return block.size() == 0 ? FluidStack.EMPTY : block.getResource(0).toStack(block.getAmountAsInt(0));
    }

    /** Fills an empty bucket. Returns nothing if there isn't a bucket of fluid to be had. */
    static ItemStack fillBucket(GameTestHelper helper, BlockPos pos) {
        ItemAccess bucket = inHand(new ItemStack(Items.BUCKET));
        return pour(fluids(helper, pos), bucket.getCapability(Capabilities.Fluid.ITEM), bucket);
    }

    /** Empties a full bucket and returns the empty one, or nothing if the fluid doesn't fit. */
    static ItemStack emptyBucket(GameTestHelper helper, BlockPos pos, ItemStack full) {
        ItemAccess bucket = inHand(full);
        return pour(bucket.getCapability(Capabilities.Fluid.ITEM), fluids(helper, pos), bucket);
    }

    /** Not {@code ItemAccess.forStack}, which can't turn an empty bucket into a full one. */
    private static ItemAccess inHand(ItemStack bucket) {
        return ItemAccess.forHandlerIndexStrict(VanillaContainerWrapper.of(new SimpleContainer(bucket)), 0);
    }

    private static ItemStack pour(ResourceHandler<FluidResource> from, ResourceHandler<FluidResource> to, ItemAccess bucket) {
        try (Transaction move = Transaction.openRoot()) {
            if (ResourceHandlerUtil.move(from, to, fluid -> true, BUCKET, move) != BUCKET) {
                return ItemStack.EMPTY;
            }
            move.commit();
            return bucket.getResource().toStack(bucket.getAmount());
        }
    }

    private static ResourceHandler<ItemResource> items(GameTestHelper helper, BlockPos pos, @Nullable Direction side) {
        return helper.getLevel().getCapability(Capabilities.Item.BLOCK, helper.absolutePos(pos), side);
    }

    private static ResourceHandler<FluidResource> fluids(GameTestHelper helper, BlockPos pos) {
        return helper.getLevel().getCapability(Capabilities.Fluid.BLOCK, helper.absolutePos(pos), null);
    }

    private Pipes() {}
}
