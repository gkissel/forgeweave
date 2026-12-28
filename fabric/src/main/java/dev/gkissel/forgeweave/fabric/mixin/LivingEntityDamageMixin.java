package dev.gkissel.forgeweave.fabric.mixin;

import java.util.Optional;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.BlocksAttacks;

import dev.gkissel.forgeweave.fabric.event.BlowHolder;
import dev.gkissel.forgeweave.fabric.event.DamageContainer;
import dev.gkissel.forgeweave.fabric.event.GameHooks;
import dev.gkissel.forgeweave.fabric.event.LivingIncomingDamageEvent;

/**
 * A blow's way through a living entity, from the last immunity check to the end of everything it causes.
 * The {@link DamageContainer} of the blow in flight sits on the target, and the one it interrupted, if
 * any, is put back when it is over.
 *
 * <p>Vanilla's own code runs unchanged between the hooks, and so does whatever other mods put there.
 */
@Mixin(LivingEntity.class)
abstract class LivingEntityDamageMixin implements BlowHolder {

    @Unique
    @Nullable
    private DamageContainer forgeweave$blow;

    /** For {@code PlayerDamageMixin}: a player has its own copy of {@code actuallyHurt}. */
    @Override
    @Nullable
    public DamageContainer forgeweave$blow() {
        return forgeweave$blow;
    }

    @WrapMethod(method = "hurtServer")
    private boolean forgeweave$keepOuterBlow(ServerLevel level, DamageSource source, float damage, Operation<Boolean> original) {
        DamageContainer outer = forgeweave$blow;
        try {
            return original.call(level, source, damage);
        } finally {
            forgeweave$blow = outer;
        }
    }

    /** The first line after the immunity checks. */
    @Inject(method = "hurtServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isSleeping()Z"), cancellable = true)
    private void forgeweave$incoming(ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir,
            @Local(argsOnly = true) LocalFloatRef damage) {
        if (damage.get() < 0.0F) {
            cir.setReturnValue(false); // as on NeoForge, where vanilla would go on with 0
            return;
        }
        LivingIncomingDamageEvent event = GameHooks.incoming((LivingEntity) (Object) this, source, damage.get(), forgeweave$blow, 20);
        if (event.isCanceled()) {
            cir.setReturnValue(false);
            return;
        }
        forgeweave$blow = event.getContainer();
        damage.set(event.getAmount());
    }

    @ModifyExpressionValue(method = "hurtServer", at = @At(value = "CONSTANT", args = "intValue=20"))
    private int forgeweave$cooldown(int ticks) {
        return forgeweave$blow == null ? ticks : GameHooks.cooldownTicks(forgeweave$blow);
    }

    @Inject(method = "hurtServer", at = @At("TAIL"))
    private void forgeweave$landed(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
        if (forgeweave$blow != null) {
            GameHooks.landed((LivingEntity) (Object) this, forgeweave$blow);
        }
    }

    /** Ordinal 1 is the call for a blow that does damage; 0 is a wind charge or the like, which does none. */
    @WrapOperation(method = "applyItemBlocking", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/world/item/component/BlocksAttacks;resolveBlockedDamage(Lnet/minecraft/world/damagesource/DamageSource;FD)Ljava/util/Optional;"))
    private Optional<Float> forgeweave$shieldBlock(BlocksAttacks shield, DamageSource source, float damage, double angle,
            Operation<Optional<Float>> original, @Cancellable CallbackInfoReturnable<Optional<Float>> cir) {
        Optional<Float> covered = original.call(shield, source, damage, angle);
        if (forgeweave$blow == null) {
            return covered;
        }
        float blocked = GameHooks.shieldBlock((LivingEntity) (Object) this, forgeweave$blow, covered.orElse(0.0F));
        if (blocked < 0.0F) {
            cir.setReturnValue(Optional.empty()); // before the shield wears
        }
        return blocked > 0.0F ? Optional.of(blocked) : Optional.empty();
    }

    @WrapOperation(method = "actuallyHurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getDamageAfterArmorAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float forgeweave$beforeArmor(LivingEntity self, DamageSource source, float damage, Operation<Float> original) {
        if (forgeweave$blow != null) {
            forgeweave$blow.setNewDamage(damage); // a shield, frost or an anvil may have changed it since
        }
        return original.call(self, source, damage);
    }

    @WrapOperation(method = "getDamageAfterArmorAbsorb", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/damagesource/CombatRules;getDamageAfterAbsorb(Lnet/minecraft/world/entity/LivingEntity;FLnet/minecraft/world/damagesource/DamageSource;FF)F"))
    private float forgeweave$armor(LivingEntity self, float damage, DamageSource source, float armor, float toughness,
            Operation<Float> original) {
        float left = original.call(self, damage, source, armor, toughness);
        return forgeweave$blow == null ? left : GameHooks.afterArmor(forgeweave$blow, left);
    }

    @WrapOperation(method = "actuallyHurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getDamageAfterMagicAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float forgeweave$afterReductions(LivingEntity self, DamageSource source, float damage, Operation<Float> original) {
        float left = original.call(self, source, damage);
        return forgeweave$blow == null ? left : GameHooks.settle(self, forgeweave$blow, left);
    }
}
