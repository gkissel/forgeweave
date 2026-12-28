package dev.gkissel.forgeweave.fabric.transfer;

import net.fabricmc.fabric.api.lookup.v1.item.ItemApiLookup;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;

import team.reborn.energy.api.EnergyStorage;

/** What blocks and items offer each other: item, fluid and energy storage. */
public final class Capabilities {
    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("forgeweave", path);
    }

    @SuppressWarnings("unchecked")
    private static <T> Class<T> type(Class<?> raw) {
        return (Class<T>) raw;
    }

    /** Item storage, which hoppers and other mods' pipes reach through Fabric's. */
    public static final class Item {
        public static final BlockCapability<ResourceHandler<ItemResource>, Direction> BLOCK = new BlockCapability<>(
                ItemStorage.SIDED, StorageAdapters::itemHandler, StorageAdapters::itemStorage);

        private Item() {}
    }

    /** Fluid storage, shared with other mods the same way. */
    public static final class Fluid {
        public static final BlockCapability<ResourceHandler<FluidResource>, Direction> BLOCK = new BlockCapability<>(
                FluidStorage.SIDED, StorageAdapters::fluidHandler, StorageAdapters::fluidStorage);
        public static final ItemCapability<ResourceHandler<FluidResource>> ITEM = new ItemCapability<>(
                ItemApiLookup.get(id("fluid"), type(ResourceHandler.class), ItemAccess.class),
                (stack, access) -> StorageAdapters.fluidHandler(FluidStorage.ITEM.find(stack, access.context())), (provider, items) -> {});

        private Fluid() {}
    }

    /** Energy storage, shared with other mods through Team Reborn's API. */
    public static final class Energy {
        public static final BlockCapability<EnergyHandler, Direction> BLOCK = new BlockCapability<>(
                EnergyStorage.SIDED, EnergyAdapters::handler, EnergyAdapters::storage);
        public static final ItemCapability<EnergyHandler> ITEM = new ItemCapability<>(
                ItemApiLookup.get(id("energy"), EnergyHandler.class, ItemAccess.class),
                (stack, access) -> EnergyAdapters.handler(EnergyStorage.ITEM.find(stack, access.context())),
                (provider, items) -> EnergyStorage.ITEM.registerForItems((stack, context) ->
                        EnergyAdapters.storage(provider.apply(stack, ItemAccess.of(context))), items));

        private Energy() {}
    }

    private Capabilities() {}
}
