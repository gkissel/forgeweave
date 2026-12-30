package dev.gkissel.forgeweave.fabric.transfer;

import net.minecraft.world.item.ItemStack;

/** What became of an item whose fluid was moved. */
public record FluidActionResult(boolean success, ItemStack result) {
    public static final FluidActionResult FAILURE = new FluidActionResult(false, ItemStack.EMPTY);

    public boolean isSuccess() {
        return success;
    }

    public ItemStack getResult() {
        return result;
    }
}
