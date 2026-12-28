package dev.gkissel.forgeweave.item;

import java.util.function.Consumer;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

import dev.gkissel.forgeweave.block.SearedLook;

/** A seared block's item, named after the {@link SearedLook} it keeps. */
public class SearedLookItem extends BlockItem {

    public SearedLookItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        SearedLook look = SearedLook.of(stack);
        return look == null ? super.getName(stack) : look.name(super.getName(stack));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip,
            TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        // Nothing ever repaints stairs and slabs, so there the line would answer a question nobody has.
        if (SearedLook.of(stack) != null && !SearedLook.isTrim(stack)) {
            tooltip.accept(Component.translatable("tooltip.forgeweave.seared_look").withStyle(ChatFormatting.GRAY));
        }
    }
}
