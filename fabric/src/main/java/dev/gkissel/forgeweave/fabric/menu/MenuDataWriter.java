package dev.gkissel.forgeweave.fabric.menu;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Added to every {@code MenuProvider}: what a menu's client side needs to know as it opens. */
public interface MenuDataWriter {
    default void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {}
}
