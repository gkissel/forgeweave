package census;

import net.minecraft.core.registries.Registries;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Runs {@link Census} on a NeoForge server. */
@Mod("forgeweave_census")
public final class NeoForgeCensus {
    public NeoForgeCensus(IEventBus modBus) {
        modBus.addListener((RegisterEvent event) -> event.register(Registries.ITEM,
                items -> Census.partnerItems().forEach((id, item) -> items.register(id, item.get()))));
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> Census.write(event.getServer()));
    }
}
