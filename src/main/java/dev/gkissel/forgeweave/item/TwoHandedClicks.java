package dev.gkissel.forgeweave.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * Keeps the off hand out of every right click while either hand holds a {@link ToolItem#TWO_HANDED}
 * weapon. In the main hand the weapon needs both hands; in the off hand it cannot be used at all.
 *
 * <p>Vanilla tries the main hand first and hands the click on when the main hand passes, so a weapon
 * could only stop the off hand by never passing. That misses the paths where the weapon is not asked,
 * such as a cooldown. These events run on the client and the server for each hand, right before the
 * hand acts, so refusing the off hand here covers all of them and leaves the main hand's click on a
 * chest or a villager alone.
 */
@EventBusSubscriber(modid = Forgeweave.MODID)
public final class TwoHandedClicks {

    /** Whether {@code player}'s off hand is out of use. The item in it stays put and keeps its passive effects. */
    public static boolean offHandLocked(Player player) {
        return player.getMainHandItem().is(ToolItem.TWO_HANDED) || player.getOffhandItem().is(ToolItem.TWO_HANDED);
    }

    private static boolean refuses(PlayerInteractEvent event) {
        return event.getHand() == InteractionHand.OFF_HAND && offHandLocked(event.getEntity());
    }

    @SubscribeEvent
    static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        if (refuses(event)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (refuses(event)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onUseEntity(PlayerInteractEvent.EntityInteract event) {
        if (refuses(event)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onUseEntityPart(PlayerInteractEvent.EntityInteractSpecific event) {
        if (refuses(event)) {
            event.setCanceled(true);
        }
    }

    /** A shield raised before the player switched to the weapon would otherwise stay up until let go. */
    @SubscribeEvent
    static void onKeepUsing(LivingEntityUseItemEvent.Tick event) {
        if (event.getEntity() instanceof Player player && player.getUsedItemHand() == InteractionHand.OFF_HAND
                && offHandLocked(player)) {
            player.stopUsingItem();
            event.setCanceled(true);
        }
    }

    private TwoHandedClicks() {}
}
