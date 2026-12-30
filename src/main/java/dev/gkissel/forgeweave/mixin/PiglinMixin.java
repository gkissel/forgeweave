package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.piglin.Piglin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.combat.SecondaryDamage;

/** A piglin answers whoever its damage names without a look at {@code minecraft:no_anger}. A side effect does not provoke it. */
@Mixin(Piglin.class)
abstract class PiglinMixin {

    @WrapWithCondition(method = "hurtServer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/monster/piglin/PiglinAi;wasHurtBy(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/monster/piglin/Piglin;Lnet/minecraft/world/entity/LivingEntity;)V"))
    private boolean forgeweave$staysCalm(ServerLevel level, Piglin piglin, LivingEntity attacker, @Local(argsOnly = true) DamageSource source) {
        return !SecondaryDamage.isSideEffect(source);
    }
}
