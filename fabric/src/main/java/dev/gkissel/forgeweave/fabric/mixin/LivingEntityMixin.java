package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalDoubleRef;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.gkissel.forgeweave.fabric.event.GameHooks;
import dev.gkissel.forgeweave.fabric.event.LivingBreatheEvent;
import dev.gkissel.forgeweave.fabric.event.LivingEntityUseItemEvent;
import dev.gkissel.forgeweave.fabric.event.LivingEvent;
import dev.gkissel.forgeweave.fabric.event.LivingFallEvent;
import dev.gkissel.forgeweave.fabric.event.LivingHealEvent;
import dev.gkissel.forgeweave.fabric.event.LivingKnockBackEvent;
import dev.gkissel.forgeweave.fabric.event.NeoForge;
import dev.gkissel.forgeweave.fabric.item.ItemHooks;

import javax.annotation.Nullable;

/** Everything about a living entity that is not the damage itself. */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
    @Shadow
    @Nullable
    protected Player lastHurtByPlayer;
    @Shadow
    protected int lastHurtByPlayerTime;
    @Shadow
    protected ItemStack useItem;
    @Shadow
    protected int useItemRemaining;

    @Shadow
    public abstract boolean isUsingItem();

    @Shadow
    public abstract void stopUsingItem();

    // ---------------------------------------------------------------- knockback, healing, death

    @Inject(method = "knockback", at = @At("HEAD"), cancellable = true)
    private void forgeweave$knockback(double power, double x, double z, CallbackInfo ci,
            @Local(argsOnly = true, ordinal = 0) LocalDoubleRef strength, @Local(argsOnly = true, ordinal = 1) LocalDoubleRef ratioX,
            @Local(argsOnly = true, ordinal = 2) LocalDoubleRef ratioZ) {
        LivingKnockBackEvent event = NeoForge.EVENT_BUS.post(
                new LivingKnockBackEvent((LivingEntity) (Object) this, (float) strength.get(), ratioX.get(), ratioZ.get()));
        if (event.isCanceled()) {
            ci.cancel();
            return;
        }
        if (event.getStrength() != event.getOriginalStrength()) {
            strength.set(event.getStrength());
        }
        ratioX.set(event.getRatioX());
        ratioZ.set(event.getRatioZ());
    }

    @Inject(method = "heal", at = @At("HEAD"), cancellable = true)
    private void forgeweave$heal(float amount, CallbackInfo ci, @Local(argsOnly = true) LocalFloatRef healed) {
        LivingHealEvent event = NeoForge.EVENT_BUS.post(new LivingHealEvent((LivingEntity) (Object) this, healed.get()));
        if (event.isCanceled() || event.getAmount() <= 0.0F) {
            ci.cancel();
        } else {
            healed.set(event.getAmount());
        }
    }

    /** Players post it from their own {@code die}, which does more after this one. */
    @Inject(method = "die", at = @At("HEAD"), cancellable = true)
    private void forgeweave$die(DamageSource source, CallbackInfo ci) {
        if (!((Object) this instanceof Player) && GameHooks.death((LivingEntity) (Object) this, source)) {
            ci.cancel();
        }
    }

    @WrapMethod(method = "dropAllDeathLoot")
    private void forgeweave$drops(ServerLevel level, DamageSource source, Operation<Void> original) {
        GameHooks.entityDrops(level, (LivingEntity) (Object) this, source, lastHurtByPlayerTime > 0,
                () -> original.call(level, source));
    }

    @ModifyExpressionValue(method = "dropExperience", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getExperienceReward(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;)I"))
    private int forgeweave$experience(int experience) {
        return GameHooks.experience((LivingEntity) (Object) this, lastHurtByPlayer, experience);
    }

    // ---------------------------------------------------------------- moving about

    /** Which fluids it is in is known, and it has not moved yet. */
    @Inject(method = "baseTick", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/entity/LivingEntity;isEyeInFluid(Lnet/minecraft/tags/TagKey;)Z"))
    private void forgeweave$breathe(CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new LivingBreatheEvent((LivingEntity) (Object) this));
    }

    @Inject(method = "causeFallDamage", at = @At("HEAD"), cancellable = true)
    private void forgeweave$fall(float fallDistance, float damageModifier, DamageSource source, CallbackInfoReturnable<Boolean> cir,
            @Local(argsOnly = true, ordinal = 0) LocalFloatRef distance, @Local(argsOnly = true, ordinal = 1) LocalFloatRef multiplier) {
        LivingFallEvent event = NeoForge.EVENT_BUS.post(
                new LivingFallEvent((LivingEntity) (Object) this, distance.get(), multiplier.get()));
        if (event.isCanceled()) {
            cir.setReturnValue(false);
            return;
        }
        distance.set(event.getDistance());
        multiplier.set(event.getDamageMultiplier());
    }

    @Inject(method = "jumpFromGround", at = @At("TAIL"))
    private void forgeweave$jump(CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new LivingEvent.LivingJumpEvent((LivingEntity) (Object) this));
    }

    @ModifyReturnValue(method = "getVisibilityPercent", at = @At("RETURN"))
    private double forgeweave$visibility(double visibility, @Nullable Entity looking) {
        return NeoForge.EVENT_BUS.post(new LivingEvent.LivingVisibilityEvent((LivingEntity) (Object) this, looking, visibility))
                .getVisibilityModifier();
    }

    // ---------------------------------------------------------------- using an item

    @Inject(method = "swing(Lnet/minecraft/world/InteractionHand;Z)V", at = @At("HEAD"), cancellable = true)
    private void forgeweave$swing(InteractionHand hand, boolean tellOwn, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        ItemStack held = self.getItemInHand(hand);
        if (ItemHooks.answers(held) && held.getItem().onEntitySwing(held, self, hand)) {
            ci.cancel();
        }
    }

    @WrapOperation(method = "updatingUsingItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;updateUsingItem(Lnet/minecraft/world/item/ItemStack;)V"))
    private void forgeweave$useTick(LivingEntity self, ItemStack item, Operation<Void> original) {
        int left = GameHooks.useTick(self, item, useItemRemaining);
        if (left != useItemRemaining && left <= 0) {
            stopUsingItem();
            return;
        }
        useItemRemaining = left;
        original.call(self, item);
    }

    @Inject(method = "releaseUsingItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;releaseUsing(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;I)V"),
            cancellable = true)
    private void forgeweave$release(CallbackInfo ci) {
        if (NeoForge.EVENT_BUS.post(new LivingEntityUseItemEvent.Stop((LivingEntity) (Object) this, useItem, useItemRemaining)).isCanceled()) {
            stopUsingItem();
            ci.cancel();
        }
    }

    @Inject(method = "stopUsingItem", at = @At("HEAD"))
    private void forgeweave$stopUsing(CallbackInfo ci) {
        if (isUsingItem() && !useItem.isEmpty() && ItemHooks.answers(useItem)) {
            useItem.getItem().onStopUsing(useItem, (LivingEntity) (Object) this, useItemRemaining);
        }
    }
}
