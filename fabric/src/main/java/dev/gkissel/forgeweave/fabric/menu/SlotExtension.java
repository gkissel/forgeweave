package dev.gkissel.forgeweave.fabric.menu;

import net.minecraft.world.inventory.Slot;

/** Added to {@code Slot}. */
public interface SlotExtension {
    /** Where the slot is in its own container. */
    default int getSlotIndex() {
        return ((Slot) this).getContainerSlot();
    }
}
