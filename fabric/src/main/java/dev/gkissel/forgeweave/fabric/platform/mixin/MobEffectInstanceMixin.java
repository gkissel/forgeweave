package dev.gkissel.forgeweave.fabric.platform.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;

import dev.gkissel.forgeweave.fabric.registry.DeferredHolder;

/** The game keeps active effects in a map by holder, so an effect of ours has to carry the registry's. */
@Mixin(MobEffectInstance.class)
abstract class MobEffectInstanceMixin {
    @Shadow
    @Final
    @Mutable
    private Holder<MobEffect> effect;

    @Inject(method = "<init>*", at = @At("RETURN"))
    private void forgeweave$unwrap(CallbackInfo info) {
        effect = DeferredHolder.unwrap(effect);
    }
}
