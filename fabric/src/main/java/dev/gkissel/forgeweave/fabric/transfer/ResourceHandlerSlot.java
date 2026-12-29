package dev.gkissel.forgeweave.fabric.transfer;

import javax.annotation.Nullable;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * A menu slot over one slot of a store. The menu code changes the stack {@link #getItem} gives it and then
 * calls {@link #setChanged}, so that stack is a copy, and {@code setChanged} writes it back.
 */
public class ResourceHandlerSlot extends Slot {
    private static final Container NO_CONTAINER = new SimpleContainer(0);

    private final ResourceHandler<ItemResource> handler;
    private final IndexModifier<ItemResource> modifier;
    private final int slotIndex;
    /** The copy the menu works on, and what the store held when it was made. */
    @Nullable
    private ItemStack working;
    private ItemStack original = ItemStack.EMPTY;

    public ResourceHandlerSlot(ResourceHandler<ItemResource> handler, IndexModifier<ItemResource> modifier, int index,
            int x, int y, Section section) {
        super(NO_CONTAINER, index, x, y, section);
        this.handler = handler;
        this.modifier = modifier;
        this.slotIndex = index;
    }

    public ResourceHandler<ItemResource> getResourceHandler() {
        return handler;
    }

    public int getSlotIndex() {
        return slotIndex;
    }

    @Override
    public ItemStack getItem() {
        ItemStack held = ItemUtil.getStack(handler, slotIndex);
        if (working == null || !ItemStack.matches(held, original)) {
            original = held;
            working = held.copy();
        }
        return working;
    }

    @Override
    public void set(ItemStack stack) {
        modifier.set(slotIndex, ItemResource.of(stack), stack.getCount());
        working = null;
    }

    @Override
    public void setChanged() {
        if (working != null && !ItemStack.matches(working, original)) {
            set(working);
        }
    }

    @Override
    public ItemStack remove(int amount) {
        ItemResource resource = handler.getResource(slotIndex);
        if (resource.isEmpty() || amount <= 0) {
            return ItemStack.EMPTY;
        }
        try (Transaction transaction = Transaction.openRoot()) {
            int taken = handler.extract(slotIndex, resource, amount, transaction);
            transaction.commit();
            working = null;
            return resource.toStack(taken);
        }
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        ItemResource resource = ItemResource.of(stack);
        return !resource.isEmpty() && handler.isValid(slotIndex, resource);
    }

    @Override
    public boolean mayPickup(Player player) {
        ItemResource resource = handler.getResource(slotIndex);
        if (resource.isEmpty()) {
            return false;
        }
        try (Transaction attempt = Transaction.openRoot()) {
            return handler.extract(slotIndex, resource, 1, attempt) == 1;
        }
    }

    @Override
    public int getMaxStackSize() {
        return handler.getCapacityAsInt(slotIndex, ItemResource.EMPTY);
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return Math.min(stack.getMaxStackSize(), handler.getCapacityAsInt(slotIndex, ItemResource.of(stack)));
    }
}
