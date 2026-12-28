package dev.gkissel.forgeweave.fabric.client;

import net.minecraft.world.effect.MobEffectInstance;

/** What an effect shows. */
public interface IClientMobEffectExtensions {
    default boolean isVisibleInInventory(MobEffectInstance instance) {
        return true;
    }
}
