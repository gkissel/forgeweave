package dev.gkissel.forgeweave.client;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientMobEffectExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.modifier.WornNightVision;

/** Keeps a helmet's {@link WornNightVision} out of the inventory's effect list; a real potion still shows there. */
@EventBusSubscriber(modid = Forgeweave.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ForgeweaveEffectClientExtensions {

    /**
     * Last, and only if nobody else took the effect: NeoForge allows one extension per effect and
     * refuses to start with two. Without this one the helmet's effect is listed, and nothing else changes.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void registerEffectClientExtensions(RegisterClientExtensionsEvent event) {
        if (event.isMobEffectRegistered(MobEffects.NIGHT_VISION.value())) {
            return;
        }
        event.registerMobEffect(new IClientMobEffectExtensions() {
            @Override
            public boolean isVisibleInInventory(MobEffectInstance instance) {
                return !(instance instanceof WornNightVision worn && worn.fromHelmetOnly());
            }
        }, MobEffects.NIGHT_VISION.value());
    }

    private ForgeweaveEffectClientExtensions() {}
}
