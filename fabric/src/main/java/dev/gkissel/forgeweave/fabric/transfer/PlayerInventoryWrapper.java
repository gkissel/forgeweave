package dev.gkissel.forgeweave.fabric.transfer;

import net.fabricmc.fabric.api.transfer.v1.item.PlayerInventoryStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.CombinedSlottedStorage;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

/** A player's inventory as a store. */
public final class PlayerInventoryWrapper {
    private final PlayerInventoryStorage storage;

    private PlayerInventoryWrapper(PlayerInventoryStorage storage) {
        this.storage = storage;
    }

    public static PlayerInventoryWrapper of(Player player) {
        return new PlayerInventoryWrapper(PlayerInventoryStorage.of(player));
    }

    /** The hotbar and the rows above it, without armor and the off hand. */
    public ResourceHandler<ItemResource> getMainSlots() {
        return StorageAdapters.itemHandler(new CombinedSlottedStorage<>(
                storage.getSlots().subList(0, Inventory.INVENTORY_SIZE)));
    }
}
