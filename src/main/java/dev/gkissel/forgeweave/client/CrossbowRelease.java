package dev.gkissel.forgeweave.client;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.CrossbowItem;
import dev.gkissel.forgeweave.item.CrossbowLoadedPayload;

/**
 * Tells the server when this player lets go of a crossbow that is fully cranked on their screen. Vanilla
 * sends the release before it fires this event, so the server always hears of the release first.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, value = Dist.CLIENT)
final class CrossbowRelease {

    /** Last, so a mod that cancels the release cancels this too. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onRelease(LivingEntityUseItemEvent.Stop event) {
        if (event.getEntity() instanceof LocalPlayer player && event.getItem().getItem() instanceof CrossbowItem crossbow
                && crossbow.releaseProgress(event.getItem(), player, event.getDuration()) >= 1.0F) {
            ClientPacketDistributor.sendToServer(
                    new CrossbowLoadedPayload(player.getUsedItemHand() == InteractionHand.MAIN_HAND));
        }
    }

    private CrossbowRelease() {}
}
