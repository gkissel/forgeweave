package dev.gkissel.forgeweave.fabric.transfer;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

import javax.annotation.Nullable;

/** What blocks and items offer each other: item, fluid and energy storage. */
public final class Capabilities {
    /** Item storage, which hoppers and other mods' pipes reach through Fabric's. */
    public static final class ItemHandler {
        public static final BlockCapability<IItemHandler, Direction> BLOCK = new BlockCapability<>(
                ItemStorage.SIDED, StorageAdapters::itemHandler, StorageAdapters::itemStorage) {
            /** A game container is used as it is, so that a menu slot over it has the stack itself in it. */
            @Nullable
            @Override
            public IItemHandler find(Level level, BlockPos pos, @Nullable Direction side) {
                IItemHandler found = super.find(level, pos, side);
                if (!StorageAdapters.isContainer(found)) {
                    return found;
                }
                Container container = HopperBlockEntity.getBlockContainer(level, pos, level.getBlockState(pos));
                return container == null ? found : container instanceof WorldlyContainer sided && side != null
                        ? new SidedInvWrapper(sided, side) : new InvWrapper(container);
            }
        };

        private ItemHandler() {}
    }

    /** Fluid storage, shared with other mods the same way. */
    public static final class FluidHandler {
        public static final BlockCapability<IFluidHandler, Direction> BLOCK = new BlockCapability<>(
                FluidStorage.SIDED, StorageAdapters::fluidHandler, StorageAdapters::fluidStorage);
        public static final ItemCapability<IFluidHandlerItem> ITEM =
                new ItemCapability<>(StorageAdapters::fluidInItem, (provider, items) -> {});

        private FluidHandler() {}
    }

    /** Energy storage, shared with other mods through Team Reborn's API. */
    public static final class EnergyStorage {
        public static final BlockCapability<IEnergyStorage, Direction> BLOCK = new BlockCapability<>(
                team.reborn.energy.api.EnergyStorage.SIDED, EnergyAdapters::handler, EnergyAdapters::storage);
        public static final ItemCapability<IEnergyStorage> ITEM = new ItemCapability<>(stack -> null,
                (provider, items) -> team.reborn.energy.api.EnergyStorage.ITEM.registerForItems(
                        (stack, context) -> EnergyAdapters.inItem(context, provider), items));

        private EnergyStorage() {}
    }

    private Capabilities() {}
}
