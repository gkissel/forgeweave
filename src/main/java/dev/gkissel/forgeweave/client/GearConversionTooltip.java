package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.NonInteractiveResultSlot;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.menu.CraftingStationMenu;
import dev.gkissel.forgeweave.recipe.GearConversion;

/**
 * What a player should know before taking a converted item ({@link GearConversion}) out of a crafting grid:
 * what the old item had that this one does not, and that its parts do not come back. Only the result slot
 * says so, so the item itself carries no warning once it is taken.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class GearConversionTooltip {
    /** The share of the old durability under which the preview says so. */
    private static final float WORTH_A_WARNING = 0.9F;

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || !event.getItemStack().has(ForgeweaveDataComponents.CONVERTED_PARTS.get())
                || !(minecraft.screen instanceof AbstractContainerScreen<?> screen)
                || screen.getSlotUnderMouse() == null || screen.getSlotUnderMouse().getItem() != event.getItemStack()) {
            return;
        }
        source(screen.getMenu(), screen.getSlotUnderMouse())
                .ifPresent(source -> GearConversion.of(minecraft.level.registryAccess(), source)
                        .ifPresent(conversion -> event.getToolTip().addAll(lines(source, conversion))));
    }

    /** The warnings for {@code source} becoming {@code conversion}: less durability, then each thing that is lost. */
    public static List<Component> lines(ItemStack source, GearConversion.Conversion conversion) {
        List<Component> lines = new ArrayList<>();
        // Diamond and netherite last about half as long here. Stone and iron are within a few points.
        if (conversion.output().getMaxDamage() < source.getMaxDamage() * WORTH_A_WARNING) {
            lines.add(Component.translatable("tooltip.forgeweave.gear_conversion.durability",
                    source.getMaxDamage(), conversion.output().getMaxDamage()).withStyle(ChatFormatting.RED));
        }
        conversion.lost().forEach(lost -> lines.add(
                Component.translatable("tooltip.forgeweave.gear_conversion.lost", lost).withStyle(ChatFormatting.RED)));
        lines.add(Component.translatable("tooltip.forgeweave.gear_conversion.parts").withStyle(ChatFormatting.GRAY));
        return lines;
    }

    /** The one item in the grid that {@code hovered} is the result of. */
    private static Optional<ItemStack> source(AbstractContainerMenu menu, Slot hovered) {
        List<Slot> grid = menu instanceof CraftingStationMenu
                ? hovered.index == CraftingStationMenu.OUTPUT_SLOT ? menu.slots.subList(0, CraftingStationMenu.GRID_SLOTS) : List.of()
                : hovered instanceof ResultSlot || hovered instanceof NonInteractiveResultSlot
                        ? menu.slots.stream().filter(slot -> slot.container instanceof CraftingContainer).toList() : List.of();
        List<ItemStack> items = grid.stream().map(Slot::getItem).filter(stack -> !stack.isEmpty()).toList();
        return items.size() == 1 ? Optional.of(items.getFirst()) : Optional.empty();
    }

    private GearConversionTooltip() {}
}
