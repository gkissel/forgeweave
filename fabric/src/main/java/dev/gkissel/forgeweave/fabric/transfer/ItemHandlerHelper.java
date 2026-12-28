package dev.gkissel.forgeweave.fabric.transfer;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/** Moves that go over all the slots of an {@link IItemHandler}. */
public final class ItemHandlerHelper {
    /** Puts {@code stack} in the first slots that take it, and returns what did not fit. */
    public static ItemStack insertItem(@Nullable IItemHandler into, ItemStack stack, boolean simulate) {
        ItemStack rest = stack;
        for (int slot = 0; into != null && slot < into.getSlots() && !rest.isEmpty(); slot++) {
            rest = into.insertItem(slot, rest, simulate);
        }
        return rest;
    }

    /** The same, but slots that hold the item already go before empty ones, as when a player picks it up. */
    public static ItemStack insertItemStacked(@Nullable IItemHandler into, ItemStack stack, boolean simulate) {
        if (into == null || !stack.isStackable() || StorageAdapters.isWithoutSlots(into)) {
            return insertItem(into, stack, simulate);
        }
        ItemStack rest = stack;
        for (int slot = 0; slot < into.getSlots() && !rest.isEmpty(); slot++) {
            if (ItemStack.isSameItemSameComponents(into.getStackInSlot(slot), rest)) {
                rest = into.insertItem(slot, rest, simulate);
            }
        }
        for (int slot = 0; slot < into.getSlots() && !rest.isEmpty(); slot++) {
            if (into.getStackInSlot(slot).isEmpty()) {
                rest = into.insertItem(slot, rest, simulate);
            }
        }
        return rest;
    }

    /** Puts {@code stack} in the player's pockets, or at their feet when those are full. */
    public static void giveItemToPlayer(Player player, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        ItemStack rest = insertItemStacked(new PlayerMainInvWrapper(player.getInventory()), stack.copy(), false);
        if (rest.getCount() != stack.getCount()) {
            player.level().playSound(null, player.getX(), player.getY() + 0.5, player.getZ(), SoundEvents.ITEM_PICKUP,
                    SoundSource.PLAYERS, 0.2F,
                    ((player.getRandom().nextFloat() - player.getRandom().nextFloat()) * 0.7F + 1.0F) * 2.0F);
        }
        if (!rest.isEmpty() && !player.level().isClientSide) {
            ItemEntity dropped = new ItemEntity(player.level(), player.getX(), player.getY() + 0.5, player.getZ(), rest);
            dropped.setPickUpDelay(40);
            dropped.setDeltaMovement(dropped.getDeltaMovement().multiply(0, 1, 0));
            player.level().addFreshEntity(dropped);
        }
    }

    private ItemHandlerHelper() {}
}
