package dev.gkissel.forgeweave.fabric.handler;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** A player's pockets without armor and off hand. */
public class PlayerMainInvWrapper extends InvWrapper {
    private final Inventory inventory;

    public PlayerMainInvWrapper(Inventory inventory) {
        super(inventory);
        this.inventory = inventory;
    }

    @Override
    public int getSlots() {
        return inventory.getNonEquipmentItems().size();
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        ItemStack rest = super.insertItem(slot, stack, simulate);
        if (!simulate && rest.getCount() != stack.getCount()) {
            inventory.getItem(slot).setPopTime(5);
        }
        return rest;
    }
}
