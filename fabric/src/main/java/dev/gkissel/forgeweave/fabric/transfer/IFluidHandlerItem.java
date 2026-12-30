package dev.gkissel.forgeweave.fabric.transfer;

import net.minecraft.world.item.ItemStack;

/** The fluid in an item. Moving some can turn the item into another, such as a bucket into a full one. */
public interface IFluidHandlerItem extends IFluidHandler {
    /** The item as it is now. */
    ItemStack getContainer();
}
