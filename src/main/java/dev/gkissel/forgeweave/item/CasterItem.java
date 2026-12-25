package dev.gkissel.forgeweave.item;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

import net.neoforged.neoforge.fluids.SimpleFluidContent;

/** A Caster or a Caster Hub in an inventory. It says what the block is for and which leftover fluid it still holds. */
public class CasterItem extends BlockItem {
    public CasterItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        tooltip.accept(Component.translatable("tooltip.forgeweave." + BuiltInRegistries.ITEM.getKey(this).getPath() + ".info")
                .withStyle(ChatFormatting.GRAY));
        for (SimpleFluidContent fluid : stack.getOrDefault(ForgeweaveDataComponents.FLUID_CONTENTS.get(),
                List.<SimpleFluidContent>of())) {
            tooltip.accept(Component.translatable("waila.forgeweave.smeltery.fluid",
                    fluid.copy().getHoverName(), fluid.getAmount() + " mB").withStyle(ChatFormatting.GRAY));
        }
    }
}
