package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;

import dev.gkissel.forgeweave.fabric.event.BlowHolder;
import dev.gkissel.forgeweave.fabric.event.DamageContainer;
import dev.gkissel.forgeweave.fabric.event.GameHooks;

/** {@link LivingEntityDamageMixin}'s armor hooks, in the copy of {@code actuallyHurt} a player has. */
@Mixin(Player.class)
abstract class PlayerDamageMixin {

    @WrapOperation(method = "actuallyHurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getDamageAfterArmorAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float forgeweave$beforeArmor(Player self, DamageSource source, float damage, Operation<Float> original) {
        DamageContainer blow = ((BlowHolder) self).forgeweave$blow();
        if (blow != null) {
            blow.setNewDamage(damage);
        }
        return original.call(self, source, damage);
    }

    @WrapOperation(method = "actuallyHurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getDamageAfterMagicAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float forgeweave$afterReductions(Player self, DamageSource source, float damage, Operation<Float> original) {
        float left = original.call(self, source, damage);
        DamageContainer blow = ((BlowHolder) self).forgeweave$blow();
        return blow == null ? left : GameHooks.settle(self, blow, left);
    }
}
