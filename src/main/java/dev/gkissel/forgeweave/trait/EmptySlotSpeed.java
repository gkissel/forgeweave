package dev.gkissel.forgeweave.trait;

import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.api.trait.Trait;
import dev.gkissel.forgeweave.client.StationText;

/**
 * Faster for every empty slot in the wielder's hotbar (issue #1735's {@code unladen}): mining, attacks
 * and draws through {@link Trait#wielderSpeedBonus}.
 *
 * @param perSlot the share of speed one empty slot adds
 * @param maxSlots how many empty slots count
 */
public record EmptySlotSpeed(float perSlot, int maxSlots) implements Trait {

    @Override
    public float wielderSpeedBonus(ItemStack stack, Player wielder) {
        return perSlot * Math.min(maxSlots, emptySlots(stack, wielder.getInventory()));
    }

    /** The empty hotbar slots there are with {@code stack} in hand, so a tool from elsewhere takes one of them. */
    private static int emptySlots(ItemStack stack, Inventory inventory) {
        int empty = 0;
        boolean inHotbar = false;
        for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
            ItemStack carried = inventory.getItem(slot);
            empty += carried.isEmpty() ? 1 : 0;
            inHotbar |= carried == stack;
        }
        return inHotbar ? empty : Math.max(0, empty - 1);
    }

    /** What the hotbar of whoever reads the tooltip gives right now, in the planner too. */
    @Override
    public void stateLines(ItemStack stack, Consumer<Component> out) {
        @Nullable Player reader = ForgeweaveTraits.tooltipReader();
        if (reader != null) {
            out.accept(Component.translatable("tooltip.forgeweave.trait.empty_slot_speed",
                            StationText.formatNumber(wielderSpeedBonus(stack, reader) * 100.0F),
                            Math.min(maxSlots, emptySlots(stack, reader.getInventory())))
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
