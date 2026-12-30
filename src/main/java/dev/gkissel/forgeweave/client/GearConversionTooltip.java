package dev.gkissel.forgeweave.client;

import java.util.List;
import java.util.stream.Stream;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.recipe.GearConversion;

/**
 * What a player should know before taking a converted item ({@link GearConversion}) out of a crafting grid:
 * what the old item had that this one does not, and that its parts do not come back. Only the result slot
 * says so, so the item itself carries no warning once it is taken.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class GearConversionTooltip {
    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        ItemStack result = event.getItemStack();
        if (minecraft.level == null || !result.has(ForgeweaveDataComponents.CONVERTED_PARTS.get())
                || !(minecraft.screen instanceof AbstractContainerScreen<?> screen)
                || screen.getSlotUnderMouse() == null || screen.getSlotUnderMouse().getItem() != result) {
            return;
        }
        GearConversion.preview(minecraft.level.registryAccess(), screen.getMenu(), screen.getSlotUnderMouse())
                .ifPresent(conversion -> event.getToolTip().addAll(lines(conversion)));
    }

    /** What the player reads: each warning in red, and what becomes of the parts. */
    public static List<Component> lines(GearConversion.Conversion conversion) {
        return Stream.concat(conversion.warnings().stream().map(warning -> warning.copy().withStyle(ChatFormatting.RED)),
                Stream.of(Component.translatable("tooltip.forgeweave.gear_conversion.parts").withStyle(ChatFormatting.GRAY)))
                .<Component>map(line -> line).toList();
    }

    private GearConversionTooltip() {}
}
