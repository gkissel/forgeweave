package dev.gkissel.forgeweave.gametest.addon;

import net.minecraft.world.item.Item;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredRegister;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * A stand-in for an Eternal Ores gear and plate. That mod makes a gear from one ingot where most take four, and
 * {@code MeltingForms} recognizes the mod by namespace, so no vanilla item can play the part.
 * {@code PlateGearCastingGameTests} pours and melts the gear. The plate is there to lose to another mod's.
 */
@Mod(Forgeweave.MODID)
public final class ForeignGear {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("eternalores");

    static {
        ITEMS.registerItem("gear_antimony", Item::new);
        ITEMS.registerItem("plate_antimony", Item::new);
    }

    public ForeignGear(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }
}
