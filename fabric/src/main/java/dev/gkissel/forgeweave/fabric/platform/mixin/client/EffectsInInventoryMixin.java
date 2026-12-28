package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import java.util.Collection;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import net.minecraft.world.effect.MobEffectInstance;

import dev.gkissel.forgeweave.fabric.client.ClientRegistrationEvents;
import dev.gkissel.forgeweave.fabric.client.IClientMobEffectExtensions;

/** Leaves the effects out of the inventory that ask for it. */
@Mixin(EffectsInInventory.class)
abstract class EffectsInInventoryMixin {
    @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getActiveEffects()Ljava/util/Collection;"))
    private Collection<MobEffectInstance> forgeweave$visible(Collection<MobEffectInstance> effects) {
        return effects.stream().filter(effect -> {
            IClientMobEffectExtensions extensions =
                    ClientRegistrationEvents.RegisterClientExtensionsEvent.of(effect.getEffect().value());
            return extensions == null || extensions.isVisibleInInventory(effect);
        }).toList();
    }
}
