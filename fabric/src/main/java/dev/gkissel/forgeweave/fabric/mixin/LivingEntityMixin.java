package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalDoubleRef;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.fabric.event.EntityTeleportEvent;
import dev.gkissel.forgeweave.fabric.event.GameHooks;
import dev.gkissel.forgeweave.fabric.event.LivingEntityUseItemEvent;
import dev.gkissel.forgeweave.fabric.event.LivingEvent;
import dev.gkissel.forgeweave.fabric.event.LivingFallEvent;
import dev.gkissel.forgeweave.fabric.event.LivingHealEvent;
import dev.gkissel.forgeweave.fabric.event.LivingKnockBackEvent;
import dev.gkissel.forgeweave.fabric.event.NeoForge;
import dev.gkissel.forgeweave.fabric.event.TeleportHolder;
import dev.gkissel.forgeweave.fabric.item.ItemHooks;

/** Everything about a living entity that is not the damage itself. */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin implements TeleportHolder {

    @Shadow
    @Nullable
    protected EntityReference<Player> lastHurtByPlayer;
    @Shadow
    protected int lastHurtByPlayerMemoryTime;
    @Shadow
    protected ItemStack useItem;
    @Shadow
    protected int useItemRemaining;

    @Shadow
    public abstract boolean isUsingItem();

    @Shadow
    public abstract void stopUsingItem();

    /** Which event the random teleport under way posts, or null for one no event is about. */
    @Unique
    private GameHooks.@Nullable Teleport forgeweave$teleport;

    @Override
    public void forgeweave$teleport(GameHooks.@Nullable Teleport kind) {
        forgeweave$teleport = kind;
    }

    // ---------------------------------------------------------------- knockback, healing, death

    @Inject(method = "knockback(DDDLnet/minecraft/world/damagesource/DamageSource;FZ)V", at = @At("HEAD"), cancellable = true)
    private void forgeweave$knockback(double power, double x, double z, DamageSource source, float damage, boolean fromEffect,
            CallbackInfo ci, @Local(argsOnly = true, ordinal = 0) LocalDoubleRef strength,
            @Local(argsOnly = true, ordinal = 1) LocalDoubleRef ratioX, @Local(argsOnly = true, ordinal = 2) LocalDoubleRef ratioZ) {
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
        GameHooks.entityDrops(level, (LivingEntity) (Object) this, source, lastHurtByPlayerMemoryTime > 0,
                () -> original.call(level, source));
    }

    @ModifyExpressionValue(method = "dropExperience", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getExperienceReward(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;)I"))
    private int forgeweave$experience(int experience) {
        return GameHooks.experience((LivingEntity) (Object) this, lastHurtByPlayer, experience);
    }

    // ---------------------------------------------------------------- moving about

    @Inject(method = "causeFallDamage", at = @At("HEAD"), cancellable = true)
    private void forgeweave$fall(double fallDistance, float damageModifier, DamageSource source, CallbackInfoReturnable<Boolean> cir,
            @Local(argsOnly = true) LocalDoubleRef distance, @Local(argsOnly = true) LocalFloatRef multiplier) {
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

    /** The one place both ways of teleporting at random end in, with a spot vanilla has found safe. */
    @WrapOperation(method = "checkPositionAndTeleport", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;teleportTo(DDD)V"))
    private void forgeweave$randomTeleport(LivingEntity self, double x, double y, double z, Operation<Void> original,
            @Cancellable CallbackInfoReturnable<Boolean> cir) {
        if (forgeweave$teleport == null) {
            original.call(self, x, y, z);
            return;
        }
        EntityTeleportEvent event = NeoForge.EVENT_BUS.post(forgeweave$teleport.to(self, x, y, z));
        if (event.isCanceled()) {
            cir.setReturnValue(false);
        } else {
            original.call(self, event.getTargetX(), event.getTargetY(), event.getTargetZ());
        }
    }

    /** The product of everything vanilla counts, before it is held between 0 and 10. */
    @ModifyArg(method = "getVisibilityPercent", index = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(DDD)D"))
    private double forgeweave$visibility(double visibility, @Local(argsOnly = true) @Nullable Entity looking) {
        return NeoForge.EVENT_BUS.post(new LivingEvent.LivingVisibilityEvent((LivingEntity) (Object) this, looking, visibility))
                .getVisibilityModifier();
    }

    // ---------------------------------------------------------------- using an item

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

    @WrapOperation(method = "releaseUsingItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;releaseUsing(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;I)V"))
    private void forgeweave$useStop(ItemStack item, Level level, LivingEntity user, int left, Operation<Void> original) {
        LivingEntityUseItemEvent.Stop event = GameHooks.useStop(user, item, left);
        if (!event.isCanceled()) {
            original.call(item, level, user, event.getDuration());
        }
    }

    @Inject(method = "stopUsingItem", at = @At("HEAD"))
    private void forgeweave$stopUsing(CallbackInfo ci) {
        if (isUsingItem() && !useItem.isEmpty() && ItemHooks.answers(useItem)) {
            useItem.getItem().onStopUsing(useItem, (LivingEntity) (Object) this, useItemRemaining);
        }
    }
}
