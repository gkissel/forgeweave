package dev.gkissel.forgeweave.fabric.platform.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;

import dev.gkissel.forgeweave.fabric.registry.DeferredHolder;

/** The other half of {@link MobEffectInstanceMixin}: looks effects up by the registry's holder too. */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
    @ModifyVariable(method = {"hasEffect", "getEffect", "removeEffect", "removeEffectNoUpdate"}, at = @At("HEAD"), argsOnly = true)
    private Holder<MobEffect> forgeweave$unwrap(Holder<MobEffect> effect) {
        return DeferredHolder.unwrap(effect);
    }
}
