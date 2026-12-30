package dev.gkissel.forgeweave.fabric.transfer;

import java.util.function.BiFunction;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

import dev.gkissel.forgeweave.fabric.event.Event;

/** Asks each block entity and item what it offers. */
public final class RegisterCapabilitiesEvent extends Event {
    public <T, C, B extends BlockEntity> void registerBlockEntity(BlockCapability<T, C> capability, BlockEntityType<B> type,
            BlockCapability.Provider<? super B, C, ? extends T> provider) {
        capability.register(type, provider);
    }

    public <T> void registerItem(ItemCapability<T> capability, BiFunction<ItemStack, Void, ? extends T> provider,
            ItemLike... items) {
        capability.register(stack -> provider.apply(stack, null), items);
    }
}
