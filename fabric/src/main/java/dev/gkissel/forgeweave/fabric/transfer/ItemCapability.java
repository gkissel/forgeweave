package dev.gkissel.forgeweave.fabric.transfer;

import java.util.function.BiFunction;

import javax.annotation.Nullable;

import net.fabricmc.fabric.api.lookup.v1.item.ItemApiLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/** Something an item offers, such as the fluid in it. */
public final class ItemCapability<T> {
    /** What other mods and the game's own items offer, before our own items are asked. */
    private final BiFunction<ItemStack, ItemAccess, T> others;
    private final ItemApiLookup<T, ItemAccess> ours;

    ItemCapability(ItemApiLookup<T, ItemAccess> ours, BiFunction<ItemStack, ItemAccess, T> others) {
        this.ours = ours;
        this.others = others;
    }

    @Nullable
    public T find(ItemStack stack, ItemAccess access) {
        if (stack.isEmpty()) {
            return null;
        }
        T own = ours.find(stack, access);
        return own != null ? own : others.apply(stack, access);
    }

    void register(BiFunction<ItemStack, ItemAccess, ? extends T> provider, ItemLike... items) {
        ours.registerForItems(provider::apply, items);
    }
}
