package dev.gkissel.forgeweave.ponder;

import dev.gkissel.forgeweave.fabric.client.ClientRegistrationEvents;
import dev.gkissel.forgeweave.fabric.loader.ModLifecycleEvent;

/** Stands in for the root project's class, which mends the NeoForge build of Ponder. */
public final class PonderClientRepairs {
    public static void onLoadComplete(ModLifecycleEvent.FMLClientSetupEvent event) {}

    public static void registerSceneRenderer(ClientRegistrationEvents.RegisterPictureInPictureRenderersEvent event) {}

    private PonderClientRepairs() {}
}
