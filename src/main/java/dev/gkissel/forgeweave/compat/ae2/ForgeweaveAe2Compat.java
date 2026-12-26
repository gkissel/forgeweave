package dev.gkissel.forgeweave.compat.ae2;

import net.neoforged.bus.api.IEventBus;

import dev.gkissel.forgeweave.caster.OrderNetworks;

/**
 * The half of Forgeweave's Applied Energistics 2 integration (issue #1329) that is safe to load without
 * AE2. It names no {@code appeng} type: {@link CasterCraftingMachine} does, and only {@link #register}
 * reaches it, which {@code Forgeweave} calls inside its {@code ModList} guard. {@code
 * Ae2SourceIsolationTest} keeps it that way.
 */
public final class ForgeweaveAe2Compat {

    /** Applied Energistics 2's mod id, which the {@code ModList} guard goes by. */
    public static final String MODID = "ae2";

    /** Called only once AE2 is confirmed present. */
    public static void register(IEventBus modEventBus) {
        modEventBus.addListener(CasterCraftingMachine::registerCapabilities);
        OrderNetworks.register(MODID, CasterCraftingMachine::isNetwork);
    }

    private ForgeweaveAe2Compat() {}
}
