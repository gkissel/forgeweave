package dev.gkissel.forgeweave.client;

import javax.annotation.Nullable;

import net.minecraft.client.player.LocalPlayer;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.movement.WaterWalking;

/**
 * Runs {@link WaterWalking} around the tick of the one player this client moves. Vanilla sends the position
 * after that tick, so the server only ever sees feet on the surface.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
final class WaterSteps {

    @Nullable
    private static LocalPlayer walker;
    @Nullable
    private static WaterWalking.Before before;

    @SubscribeEvent
    static void onTickPre(PlayerTickEvent.Pre event) {
        if (event.getEntity() instanceof LocalPlayer player) {
            before = WaterWalking.Before.of(player, before);
        }
    }

    @SubscribeEvent
    static void onTickPost(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof LocalPlayer player) || before == null) {
            return;
        }
        boolean on = WaterWalking.after(player, before);
        if (on != (walker == player)) {
            walker = on ? player : null;
            PacketDistributor.sendToServer(new WaterWalking.Payload(on));
        }
    }

    private WaterSteps() {}
}
