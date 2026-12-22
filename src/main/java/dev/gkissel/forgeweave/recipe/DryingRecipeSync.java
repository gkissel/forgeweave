package dev.gkissel.forgeweave.recipe;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * Sends the Drying Rack's rows to every joining or reloading client. 26.1 keeps recipes on the
 * server, and the JEI drying category needs them on the client; {@code client.ClientDryingRecipes}
 * keeps what arrives.
 */
@EventBusSubscriber(modid = Forgeweave.MODID)
public final class DryingRecipeSync {
    @SubscribeEvent
    static void onDatapackSync(OnDatapackSyncEvent event) {
        event.sendRecipes(ForgeweaveRecipeSerializers.DRYING_TYPE.get());
    }

    private DryingRecipeSync() {}
}
