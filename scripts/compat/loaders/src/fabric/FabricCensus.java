package census;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

/** Runs {@link Census} on a Fabric server. A server entry point runs after every mod's main one. */
public final class FabricCensus implements DedicatedServerModInitializer {
    @Override
    public void onInitializeServer() {
        Census.partnerItems().forEach((id, item) -> Registry.register(BuiltInRegistries.ITEM, id, item.get()));
        StandIns.register();
        ServerLifecycleEvents.SERVER_STARTED.register(Census::write);
    }
}
