package dev.gkissel.forgeweave.fabric.transfer;

import javax.annotation.Nullable;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorageUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** What a bucket in the hand does to a tank. */
public final class FluidUtil {
    /** The first fluid {@code stack} holds. */
    public static FluidStack getFirstStackContained(ItemStack stack) {
        ResourceHandler<FluidResource> held = ItemAccess.forStack(stack.copyWithCount(1)).getCapability(Capabilities.Fluid.ITEM);
        if (held != null) {
            for (int index = 0; index < held.size(); index++) {
                FluidStack fluid = held.getResource(index).toStack(held.getAmountAsInt(index));
                if (!fluid.isEmpty()) {
                    return fluid;
                }
            }
        }
        return FluidStack.EMPTY;
    }

    /** Fills what the player holds from {@code tank}, or empties it into there, with the sound for it. */
    public static boolean interactWithFluidHandler(Player player, InteractionHand hand, @Nullable BlockPos pos,
            ResourceHandler<FluidResource> tank, @Nullable TransactionContext transaction) {
        return FluidStorageUtil.interactWithFluidStorage(StorageAdapters.fluidStorage(tank), player, hand);
    }

    private FluidUtil() {}
}
