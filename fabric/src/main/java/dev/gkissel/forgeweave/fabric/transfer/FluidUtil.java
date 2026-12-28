package dev.gkissel.forgeweave.fabric.transfer;

import java.util.Optional;

import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorageUtil;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/** What a bucket in the hand does to a tank. */
public final class FluidUtil {
    public static Optional<IFluidHandlerItem> getFluidHandler(ItemStack stack) {
        return Optional.ofNullable(Capabilities.FluidHandler.ITEM.find(stack));
    }

    /** The first fluid {@code stack} holds. */
    public static Optional<FluidStack> getFluidContained(ItemStack stack) {
        return getFluidHandler(stack.copyWithCount(1)).map(held -> {
            for (int tank = 0; tank < held.getTanks(); tank++) {
                if (!held.getFluidInTank(tank).isEmpty()) {
                    return held.getFluidInTank(tank);
                }
            }
            return null;
        });
    }

    /** Fills one {@code container} with up to {@code most} from {@code from}. The result is the filled item. */
    public static FluidActionResult tryFillContainer(ItemStack container, IFluidHandler from, int most, @Nullable Player player, boolean execute) {
        return move(getFluidHandler(container.copyWithCount(1)).orElse(null), from, false, most, execute);
    }

    /** Empties one {@code container} into {@code into}, up to {@code most}. The result is the emptied item. */
    public static FluidActionResult tryEmptyContainer(ItemStack container, IFluidHandler into, int most, @Nullable Player player, boolean execute) {
        return move(getFluidHandler(container.copyWithCount(1)).orElse(null), into, true, most, execute);
    }

    private static FluidActionResult move(@Nullable IFluidHandlerItem item, IFluidHandler tank, boolean emptying, int most, boolean execute) {
        if (item == null) {
            return FluidActionResult.FAILURE;
        }
        IFluidHandler from = emptying ? item : tank;
        IFluidHandler into = emptying ? tank : item;
        FluidStack offered = from.drain(most, IFluidHandler.FluidAction.SIMULATE);
        FluidStack taken = offered.isEmpty() ? offered
                : from.drain(offered.copyWithAmount(into.fill(offered, IFluidHandler.FluidAction.SIMULATE)), IFluidHandler.FluidAction.SIMULATE);
        if (taken.isEmpty()) {
            return FluidActionResult.FAILURE;
        }
        if (execute) {
            into.fill(from.drain(taken, IFluidHandler.FluidAction.EXECUTE), IFluidHandler.FluidAction.EXECUTE);
        }
        return new FluidActionResult(true, item.getContainer());
    }

    /** Fills what the player holds from {@code tank}, or empties it into there, with the sound for it. */
    public static boolean interactWithFluidHandler(Player player, InteractionHand hand, IFluidHandler tank) {
        return FluidStorageUtil.interactWithFluidStorage(StorageAdapters.fluidStorage(tank), player, hand);
    }

    /**
     * Empties {@code held}, which the player has in a hand, into {@code tank}. The emptied item goes to that hand
     * or to the player's pockets, and the result is what the hand has then.
     *
     * @param most how much to move at once, which is a bucket
     */
    public static FluidActionResult tryEmptyContainerAndStow(ItemStack held, IFluidHandler tank, IItemHandler pockets, int most,
            Player player, boolean execute) {
        InteractionHand hand = player.getMainHandItem() == held ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        ContainerItemContext context = ContainerItemContext.forPlayerInteraction(player, hand);
        Storage<FluidVariant> from = context.find(FluidStorage.ITEM);
        FluidVariant fluid = StorageUtil.findStoredResource(from);
        long moved = fluid == null ? 0 : Transactions.run(!execute, open -> StorageUtil.move(from,
                StorageAdapters.fluidStorage(tank), found -> true, most * FluidConstants.BUCKET / 1000, open));
        if (moved == 0) {
            return FluidActionResult.FAILURE;
        }
        SoundEvent sound = FluidVariantAttributes.getEmptySound(fluid);
        if (execute) {
            player.level().playSound(null, player.getX(), player.getY() + 0.5, player.getZ(), sound, SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        return new FluidActionResult(true, player.getItemInHand(hand));
    }

    private FluidUtil() {}
}
