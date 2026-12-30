package dev.gkissel.forgeweave.mixin;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import dev.gkissel.forgeweave.trait.ForgeweaveTraits;

/**
 * The way in for {@code Trait#harmfulEffectCut}: NeoForge's effect events cannot replace the effect. It changes
 * the argument at the head of the method and takes no instruction from another mod.
 */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {

    @ModifyVariable(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            at = @At("HEAD"), argsOnly = true)
    private MobEffectInstance forgeweave$shortenHarmful(MobEffectInstance effect, MobEffectInstance unused, Entity source) {
        return ForgeweaveTraits.shortenHarmful((LivingEntity) (Object) this, effect);
    }
}
