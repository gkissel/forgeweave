package dev.gkissel.forgeweave.fabric.event;

import java.util.List;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** The lines of an item's tooltip are written and may still change. Posted on a client only. */
public final class ItemTooltipEvent extends Event {
    private final ItemStack stack;
    private final Item.TooltipContext context;
    private final TooltipFlag flags;
    private final List<Component> lines;

    public ItemTooltipEvent(ItemStack stack, Item.TooltipContext context, TooltipFlag flags, List<Component> lines) {
        this.stack = stack;
        this.context = context;
        this.flags = flags;
        this.lines = lines;
    }

    public ItemStack getItemStack() {
        return stack;
    }

    public Item.TooltipContext getContext() {
        return context;
    }

    public TooltipFlag getFlags() {
        return flags;
    }

    public List<Component> getToolTip() {
        return lines;
    }
}
