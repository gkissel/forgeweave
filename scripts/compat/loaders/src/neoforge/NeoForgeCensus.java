package census;

import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** Runs {@link Census} on a NeoForge server. */
@Mod("forgeweave_census")
public final class NeoForgeCensus {
    public NeoForgeCensus() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> Census.write(event.getServer()));
    }
}
