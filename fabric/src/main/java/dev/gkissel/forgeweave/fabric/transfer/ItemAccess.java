package dev.gkissel.forgeweave.fabric.transfer;

import javax.annotation.Nullable;

import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** A place an item sits in, so that filling or charging the item can put the changed item back. */
public final class ItemAccess {
    private final ContainerItemContext context;

    private ItemAccess(ContainerItemContext context) {
        this.context = context;
    }

    static ItemAccess of(ContainerItemContext context) {
        return new ItemAccess(context);
    }

    /** A look at a stack that nothing is written back to. */
    public static ItemAccess forStack(ItemStack stack) {
        return new ItemAccess(ContainerItemContext.withConstant(stack));
    }

    /** What a player holds. In creative the held item stays as it is. */
    public static ItemAccess forPlayerInteraction(Player player, InteractionHand hand) {
        return new ItemAccess(ContainerItemContext.forPlayerInteraction(player, hand));
    }

    public static ItemAccess forHandlerIndex(ResourceHandler<ItemResource> handler, int index) {
        return new ItemAccess(ContainerItemContext.ofSingleSlot(StorageAdapters.itemSlot(handler, index)));
    }

    /** The same, but with nowhere else to put what does not fit. */
    public static ItemAccess forHandlerIndexStrict(ResourceHandler<ItemResource> handler, int index) {
        return forHandlerIndex(handler, index);
    }

    /** Handles one item of the stack at a time, which Fabric's item storages always do. */
    public ItemAccess oneByOne() {
        return this;
    }

    ContainerItemContext context() {
        return context;
    }

    public ItemResource getResource() {
        return ItemResource.of(context.getItemVariant().toStack());
    }

    public int getAmount() {
        return (int) Math.min(Integer.MAX_VALUE, context.getMainSlot().getAmount());
    }

    /** Turns up to {@code amount} of the items here into {@code into}, and says how many. */
    public int exchange(ItemResource into, int amount, TransactionContext transaction) {
        return (int) context.exchange(ItemVariant.of(into.toStack()), amount, transaction.fabric());
    }

    @Nullable
    public <T> T getCapability(ItemCapability<T> capability) {
        return capability.find(context.getItemVariant().toStack((int) context.getMainSlot().getAmount()), this);
    }
}
