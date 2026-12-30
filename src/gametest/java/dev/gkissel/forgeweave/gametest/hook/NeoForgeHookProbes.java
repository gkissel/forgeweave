package dev.gkissel.forgeweave.gametest.hook;

import net.minecraft.core.registries.Registries;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

import dev.gkissel.forgeweave.Forgeweave;

/** Hooks the shared tests into NeoForge's GameTest run. Fabric has its own entry point for the same job. */
@EventBusSubscriber(modid = Forgeweave.MODID)
final class NeoForgeHookProbes {

    @SubscribeEvent
    static void onRegister(RegisterEvent event) {
        event.register(Registries.ITEM, HookProbeContent.ITEM_ID, HookProbeContent::createItem);
        event.register(Registries.BLOCK, HookProbeContent.BLOCK_ID, HookProbeContent::createBlock);
    }

    @SubscribeEvent
    static void onSetup(FMLCommonSetupEvent event) {
        HookProbes.register();
    }

    private NeoForgeHookProbes() {}
}
