package dev.gkissel.forgeweave.fabric.transfer;

import net.minecraft.world.item.ItemStack;

/** Reads item stores as stacks. */
public final class ItemUtil {
    public static ItemStack getStack(ResourceHandler<ItemResource> handler, int index) {
        return handler.getResource(index).toStack(handler.getAmountAsInt(index));
    }

    private ItemUtil() {}
}
