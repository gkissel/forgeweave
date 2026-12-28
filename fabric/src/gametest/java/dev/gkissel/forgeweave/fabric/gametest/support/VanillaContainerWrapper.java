package dev.gkissel.forgeweave.fabric.gametest.support;

import net.fabricmc.fabric.api.transfer.v1.item.ContainerStorage;
import net.minecraft.world.Container;

import dev.gkissel.forgeweave.fabric.transfer.ItemResource;
import dev.gkissel.forgeweave.fabric.transfer.ResourceHandler;
import dev.gkissel.forgeweave.fabric.transfer.StorageAdapters;

/** One of the game's containers as an item store. */
public final class VanillaContainerWrapper {
    public static ResourceHandler<ItemResource> of(Container container) {
        return StorageAdapters.itemHandler(ContainerStorage.of(container, null));
    }

    private VanillaContainerWrapper() {}
}
