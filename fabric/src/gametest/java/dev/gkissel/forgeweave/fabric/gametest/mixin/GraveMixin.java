package dev.gkissel.forgeweave.fabric.gametest.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

import dev.gkissel.forgeweave.fabric.gametest.support.Grave;

/** A graves mod that takes the inventory where most of them do: right before the game drops it. */
@Mixin(LivingEntity.class)
abstract class GraveMixin {
    @Inject(method = "dropAllDeathLoot", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;dropEquipment(Lnet/minecraft/server/level/ServerLevel;)V"))
    private void forgeweave$bury(ServerLevel level, DamageSource source, CallbackInfo info) {
        if (Grave.take((LivingEntity) (Object) this, Grave.Kind.BEFORE_DROPS)) {
            info.cancel();
        }
    }
}
