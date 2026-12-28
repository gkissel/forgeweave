package census;

import java.util.List;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

import dev.gkissel.forgeweave.fabric.data.ForgeweaveFabricConditions;

/** Runs {@link Census} on a Fabric server. A server entry point runs after every mod's main one. */
public final class FabricCensus implements DedicatedServerModInitializer {
    @Override
    public void onInitializeServer() {
        Census.partnerItems().forEach((id, item) -> Registry.register(BuiltInRegistries.ITEM, id, item.get()));
<<<<<<< HEAD
        StandIns.register();
        // The config is not on Fabric yet, so the `off` pass answers for it. Drop this once it reads the files.
        String off = System.getProperty("forgeweave.census.off");
        if (off != null) {
            ForgeweaveFabricConditions.readTogglesWith(toggle -> !List.of(off.split(",")).contains(toggle));
        }
=======
>>>>>>> origin/fabric/data
        ServerLifecycleEvents.SERVER_STARTED.register(Census::write);
    }
}
