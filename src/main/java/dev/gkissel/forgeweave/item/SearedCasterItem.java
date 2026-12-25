package dev.gkissel.forgeweave.item;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

import net.neoforged.neoforge.fluids.SimpleFluidContent;

/** The seared Caster in an inventory, listing the leftover fluid it was picked up with. */
public class SearedCasterItem extends BlockItem {
    public SearedCasterItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        for (SimpleFluidContent fluid : stack.getOrDefault(ForgeweaveDataComponents.FLUID_CONTENTS.get(),
                List.<SimpleFluidContent>of())) {
            tooltip.accept(Component.translatable("waila.forgeweave.smeltery.fluid",
                    fluid.copy().getHoverName(), fluid.getAmount() + " mb").withStyle(ChatFormatting.GRAY));
        }
    }
}
