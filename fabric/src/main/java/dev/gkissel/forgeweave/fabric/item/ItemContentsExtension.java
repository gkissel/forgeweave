package dev.gkissel.forgeweave.fabric.item;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/** Added to {@code ItemContainerContents}: the items a container carries, by slot. */
public interface ItemContentsExtension {
    default int getSlots() {
        return ((ItemContainerContents) (Object) this).items.size();
    }

    default ItemStack getStackInSlot(int slot) {
        return ((ItemContainerContents) (Object) this).items.get(slot).copy();
    }
}
