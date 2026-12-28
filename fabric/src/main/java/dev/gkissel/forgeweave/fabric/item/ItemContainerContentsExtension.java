package dev.gkissel.forgeweave.fabric.item;

import java.util.List;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/** Added to {@code ItemContainerContents}: its slots, empty ones in between included. */
public interface ItemContainerContentsExtension {
    private List<ItemStack> slots() {
        return ((ItemContainerContents) (Object) this).allItemsCopyStream().toList();
    }

    default int getSlots() {
        return slots().size();
    }

    default ItemStack getStackInSlot(int slot) {
        return slots().get(slot);
    }
}
