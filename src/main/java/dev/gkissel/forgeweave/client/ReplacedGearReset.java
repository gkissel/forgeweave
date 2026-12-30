package dev.gkissel.forgeweave.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.tool.ReplacedGear;

/** Forgets what {@link ReplacedGear} blocked on the server just left, for a next one that never says. */
@EventBusSubscriber(modid = Forgeweave.MODID, value = Dist.CLIENT)
final class ReplacedGearReset {

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ReplacedGear.forgetServer();
    }

    private ReplacedGearReset() {}
}
