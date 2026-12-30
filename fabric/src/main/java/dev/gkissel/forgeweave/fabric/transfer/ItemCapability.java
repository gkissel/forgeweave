package dev.gkissel.forgeweave.fabric.transfer;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

import javax.annotation.Nullable;

/** Something an item offers, such as the fluid in it. */
public final class ItemCapability<T> {
    private final Map<Item, Function<ItemStack, ? extends T>> ours = new HashMap<>();
    /** What other mods and the game's own items offer. */
    private final Function<ItemStack, T> others;
    /** Offers what our own items have to other mods. */
    private final BiConsumer<Function<ItemStack, ? extends T>, ItemLike[]> outside;

    ItemCapability(Function<ItemStack, T> others, BiConsumer<Function<ItemStack, ? extends T>, ItemLike[]> outside) {
        this.others = others;
        this.outside = outside;
    }

    @Nullable
    public T find(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        Function<ItemStack, ? extends T> own = ours.get(stack.getItem());
        return own != null ? own.apply(stack) : others.apply(stack);
    }

    void register(Function<ItemStack, ? extends T> provider, ItemLike... items) {
        for (ItemLike item : items) {
            ours.put(item.asItem(), provider);
        }
        outside.accept(provider, items);
    }
}
