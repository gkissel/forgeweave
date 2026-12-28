package dev.gkissel.forgeweave.fabric;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.gkissel.forgeweave.fabric.data.ForgeweaveFabricBiomes;
import dev.gkissel.forgeweave.fabric.data.ForgeweaveFabricConditions;
import dev.gkissel.forgeweave.fabric.data.ForgeweaveFabricLoot;
import dev.gkissel.forgeweave.fabric.platform.ModLoading;

/** The Fabric entry point, the counterpart of the root project's {@code Forgeweave} constructor. */
public final class ForgeweaveFabric implements ModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("forgeweave");

    @Override
    public void onInitialize() {
        LOGGER.info("Forgeweave is starting on Fabric");
        ForgeweaveFabricConditions.register();
        ForgeweaveFabricLoot.register();
        ModLoading.run();
        ForgeweaveFabricBiomes.register();
    }
}
