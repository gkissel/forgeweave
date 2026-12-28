package dev.gkissel.forgeweave.fabric.handler;

import java.util.Optional;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorageUtil;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.block.TransferBridge;
import dev.gkissel.forgeweave.fabric.fluid.SoundActions;
import dev.gkissel.forgeweave.fabric.transfer.Capabilities;
import dev.gkissel.forgeweave.fabric.transfer.FluidResource;
import dev.gkissel.forgeweave.fabric.transfer.ItemAccess;
import dev.gkissel.forgeweave.fabric.transfer.ResourceHandler;
import dev.gkissel.forgeweave.fabric.transfer.ResourceHandlerUtil;
import dev.gkissel.forgeweave.fabric.transfer.ResourceStack;
import dev.gkissel.forgeweave.fabric.transfer.StorageAdapters;

/** What a bucket in the hand does to a tank in the old shape. */
public final class FluidUtil {
    /** The fluids {@code stack} holds, to look at. */
    public static Optional<IFluidHandler> getFluidHandler(ItemStack stack) {
        ResourceHandler<FluidResource> held = ItemAccess.forStack(stack.copyWithCount(1)).getCapability(Capabilities.Fluid.ITEM);
        return Optional.ofNullable(held).map(IFluidHandler::of);
    }

    /** Fills what the player holds from {@code tank}, or empties it into there, with the sound for it. */
    public static boolean interactWithFluidHandler(Player player, InteractionHand hand, FluidTank tank) {
        ResourceHandler<FluidResource> store = TransferBridge.fluids(tank, TransferBridge.tankState(tank, () -> {}));
        return FluidStorageUtil.interactWithFluidStorage(StorageAdapters.fluidStorage(store), player, hand);
    }

    /**
     * Empties {@code held}, which the player has in a hand, into {@code tank}. The emptied item goes to that hand
     * or to the player's pockets, and the result is what the hand has then.
     */
    public static FluidActionResult tryEmptyContainerAndStow(ItemStack held, IFluidHandler tank, IItemHandler pockets, int most,
            Player player, boolean execute) {
        InteractionHand hand = player.getMainHandItem() == held ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        ResourceHandler<FluidResource> from = ItemAccess.forPlayerInteraction(player, hand).getCapability(Capabilities.Fluid.ITEM);
        ResourceStack<FluidResource> moved = from == null ? null
                : ResourceHandlerUtil.moveFirst(from, TransferBridge.deferredFluids(tank), fluid -> true, most, null);
        if (moved == null) {
            return FluidActionResult.FAILURE;
        }
        SoundEvent sound = moved.resource().getFluidType().getSound(SoundActions.BUCKET_EMPTY);
        if (sound != null) {
            player.level().playSound(null, player.getX(), player.getY() + 0.5, player.getZ(), sound, SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        return new FluidActionResult(true, player.getItemInHand(hand));
    }

    private FluidUtil() {}
}
