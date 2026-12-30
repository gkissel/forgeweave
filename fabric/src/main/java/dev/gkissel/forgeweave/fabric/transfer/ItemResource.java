package dev.gkissel.forgeweave.fabric.transfer;

import java.util.function.UnaryOperator;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/** An item and its components, without an amount. */
public final class ItemResource implements Resource {
    public static final ItemResource EMPTY = new ItemResource(ItemStack.EMPTY);

    /** A stack of one, never handed out or changed. */
    private final ItemStack stack;

    private ItemResource(ItemStack stack) {
        this.stack = stack;
    }

    public static ItemResource of(ItemStack stack) {
        return stack.isEmpty() ? EMPTY : new ItemResource(stack.copyWithCount(1));
    }

    public static ItemResource of(ItemLike item) {
        return of(new ItemStack(item));
    }

    public static ItemResource of(Holder<Item> item, DataComponentPatch components) {
        return of(new ItemStack(item, 1, components));
    }

    @Override
    public boolean isEmpty() {
        return stack.isEmpty();
    }

    public Item getItem() {
        return stack.getItem();
    }

    public boolean is(TagKey<Item> tag) {
        return stack.is(tag);
    }

    public boolean is(ItemLike item) {
        return stack.is(item.asItem());
    }

    public boolean matches(ItemStack other) {
        return ItemStack.isSameItemSameComponents(stack, other);
    }

    public ItemStack toStack() {
        return stack.copy();
    }

    public ItemStack toStack(int count) {
        return isEmpty() || count <= 0 ? ItemStack.EMPTY : stack.copyWithCount(count);
    }

    public int getMaxStackSize() {
        return stack.getMaxStackSize();
    }

    public DataComponentPatch getComponentsPatch() {
        return stack.getComponentsPatch();
    }

    @Nullable
    public <D> D get(DataComponentType<? extends D> type) {
        return stack.get(type);
    }

    public <D> D getOrDefault(DataComponentType<? extends D> type, D fallback) {
        return stack.getOrDefault(type, fallback);
    }

    public <D> ItemResource with(DataComponentType<D> type, @Nullable D value) {
        return changed(copy -> {
            copy.set(type, value);
            return copy;
        });
    }

    public <D> ItemResource with(Supplier<? extends DataComponentType<D>> type, @Nullable D value) {
        return with(type.get(), value);
    }

    public ItemResource without(DataComponentType<?> type) {
        return changed(copy -> {
            copy.remove(type);
            return copy;
        });
    }

    private ItemResource changed(UnaryOperator<ItemStack> change) {
        return isEmpty() ? this : new ItemResource(change.apply(stack.copy()));
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ItemResource that && ItemStack.isSameItemSameComponents(stack, that.stack);
    }

    @Override
    public int hashCode() {
        return ItemStack.hashItemAndComponents(stack);
    }

    @Override
    public String toString() {
        return stack.toString();
    }
}
