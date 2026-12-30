package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.gkissel.forgeweave.combat.CalledBolt;
import dev.gkissel.forgeweave.combat.Refusal;

/** Names the player in the damage of a {@link CalledBolt}, and puts out its fire on whoever it may not hurt. */
@Mixin(Entity.class)
abstract class EntityMixin {

    @Inject(method = "thunderHit", at = @At("HEAD"))
    private void forgeweave$rememberFire(ServerLevel level, LightningBolt bolt, CallbackInfo info,
            @Share("fire") LocalIntRef fire) {
        fire.set(((Entity) (Object) this).getRemainingFireTicks());
    }

    @WrapOperation(method = "thunderHit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean forgeweave$creditTheCaller(Entity struck, DamageSource source, float damage, Operation<Boolean> hurt,
            @Local(argsOnly = true) LightningBolt bolt, @Share("fire") LocalIntRef fire) {
        if (!(bolt instanceof CalledBolt called)) {
            return hurt.call(struck, source, damage);
        }
        DamageSource credited = called.credited(struck, source);
        try (Refusal refusal = Refusal.watch(called.getCause(), struck, credited)) {
            boolean landed = hurt.call(struck, credited, damage);
            if (refusal.refused()) {
                struck.setRemainingFireTicks(fire.get());
            }
            return landed;
        }
    }
}
