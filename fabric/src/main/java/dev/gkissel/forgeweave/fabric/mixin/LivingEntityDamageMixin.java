package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.gkissel.forgeweave.fabric.event.BlowHolder;
import dev.gkissel.forgeweave.fabric.event.DamageContainer;
import dev.gkissel.forgeweave.fabric.event.GameHooks;
import dev.gkissel.forgeweave.fabric.event.LivingIncomingDamageEvent;
import dev.gkissel.forgeweave.fabric.item.ItemAbilities;
import dev.gkissel.forgeweave.fabric.item.ItemHooks;

import javax.annotation.Nullable;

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

    @WrapMethod(method = "hurt")
    private boolean forgeweave$keepOuterBlow(DamageSource source, float damage, Operation<Boolean> original) {
        DamageContainer outer = forgeweave$blow;
        try {
            return original.call(source, damage);
        } finally {
            forgeweave$blow = outer;
        }
    }

    /** The first line after the immunity checks. */
    @Inject(method = "hurt", at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/world/entity/LivingEntity;isSleeping()Z"), cancellable = true)
    private void forgeweave$incoming(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir,
            @Local(argsOnly = true) LocalFloatRef damage) {
        LivingIncomingDamageEvent event = GameHooks.incoming((LivingEntity) (Object) this, source, damage.get(), forgeweave$blow, 20);
        if (event.isCanceled()) {
            cir.setReturnValue(false);
            return;
        }
        forgeweave$blow = event.getContainer();
        damage.set(event.getAmount());
    }

    @ModifyExpressionValue(method = "hurt", at = @At(value = "CONSTANT", args = "intValue=20"))
    private int forgeweave$cooldown(int ticks) {
        return forgeweave$blow == null ? ticks : GameHooks.cooldownTicks(forgeweave$blow);
    }

    // ---------------------------------------------------------------- a shield

    @ModifyExpressionValue(method = "hurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;isDamageSourceBlocked(Lnet/minecraft/world/damagesource/DamageSource;)Z"))
    private boolean forgeweave$shieldBlock(boolean covered) {
        return forgeweave$blow == null ? covered : GameHooks.shieldBlock((LivingEntity) (Object) this, forgeweave$blow, covered);
    }

    @WrapOperation(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;hurtCurrentlyUsedShield(F)V"))
    private void forgeweave$wearShield(LivingEntity self, float damage, Operation<Void> original, @Share("faced") LocalFloatRef faced) {
        faced.set(damage);
        float wear = forgeweave$blow == null ? damage : GameHooks.shieldDamage(forgeweave$blow);
        if (wear > 0.0F) {
            original.call(self, wear);
        }
    }

    /** Vanilla has just called all of the blow blocked. A listener may have left some of it. */
    @Inject(method = "hurt", at = @At(value = "FIELD", ordinal = 0, target = "Lnet/minecraft/tags/DamageTypeTags;IS_PROJECTILE:Lnet/minecraft/tags/TagKey;"))
    private void forgeweave$partlyBlocked(CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) LocalFloatRef damage,
            @Local(ordinal = 2) LocalFloatRef blocked, @Share("faced") LocalFloatRef faced) {
        if (forgeweave$blow != null) {
            blocked.set(forgeweave$blow.getBlockedDamage());
            damage.set(Math.max(0.0F, faced.get() - forgeweave$blow.getBlockedDamage()));
        }
    }

    /** A shield of ours can be too broken to block, though it is held up the same way. */
    @ModifyReturnValue(method = "isBlocking", at = @At("RETURN"))
    private boolean forgeweave$canStillBlock(boolean blocking) {
        ItemStack used = ((LivingEntity) (Object) this).getUseItem();
        return blocking && (!ItemHooks.answers(used) || used.canPerformAction(ItemAbilities.SHIELD_BLOCK));
    }

    /** What takes a shield down with a hit. */
    @ModifyReturnValue(method = "canDisableShield", at = @At("RETURN"))
    private boolean forgeweave$disablesShields(boolean axe) {
        LivingEntity self = (LivingEntity) (Object) this;
        ItemStack held = self.getMainHandItem();
        return ItemHooks.answers(held) ? held.getItem().canDisableShield(held, ItemStack.EMPTY, self, self) : axe;
    }

    // ---------------------------------------------------------------- what gets through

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
        return forgeweave$blow == null ? left : GameHooks.settle(self, forgeweave$blow, damage, left);
    }

    @ModifyExpressionValue(method = "actuallyHurt", at = @At(value = "INVOKE", ordinal = 0, target = "Ljava/lang/Math;max(FF)F"))
    private float forgeweave$afterAbsorption(float left) {
        DamageContainer blow = forgeweave$blow;
        if (blow != null) {
            blow.absorbed(left);
        }
        return left;
    }

    @Inject(method = "actuallyHurt", at = @At("RETURN"))
    private void forgeweave$landed(DamageSource source, float damage, CallbackInfo info) {
        GameHooks.landed((LivingEntity) (Object) this, forgeweave$blow);
    }
}
