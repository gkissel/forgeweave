package dev.gkissel.forgeweave.fabric.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.fabric.event.NeoForge;

import javax.annotation.Nullable;

/**
 * Where Forgeweave tells other NeoForge mods what a player does with a bow or a crafting table. Fabric has
 * no event any mod would listen to for these, so nobody is told and the answer is always "go on".
 */
public final class EventHooks {
    /** @return the answer that replaces drawing the bow, or null to draw it */
    @Nullable
    public static InteractionResultHolder<ItemStack> onArrowNock(ItemStack bow, Level level, Player player, InteractionHand hand, boolean hasAmmo) {
        return null;
    }

    /** @return the ticks the bow counts as drawn for */
    public static int onArrowLoose(ItemStack bow, Level level, Player player, int charge, boolean hasAmmo) {
        return charge;
    }

    public static void firePlayerCraftingEvent(Player player, ItemStack crafted, net.minecraft.world.Container grid) {}

    private EventHooks() {}
}
