package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.gkissel.forgeweave.fabric.event.AttackEntityEvent;
import dev.gkissel.forgeweave.fabric.event.CriticalHitEvent;
import dev.gkissel.forgeweave.fabric.event.GameHooks;
import dev.gkissel.forgeweave.fabric.event.MiningTarget;
import dev.gkissel.forgeweave.fabric.event.NeoForge;
import dev.gkissel.forgeweave.fabric.event.PlayerEvent;
import dev.gkissel.forgeweave.fabric.event.PlayerInteractEvent;
import dev.gkissel.forgeweave.fabric.event.PlayerTickEvent;
import dev.gkissel.forgeweave.fabric.event.PlayerXpEvent;
import dev.gkissel.forgeweave.fabric.item.ItemAbilities;
import dev.gkissel.forgeweave.fabric.item.ItemHooks;

import javax.annotation.Nullable;

/** A player's swings, mining speed, experience, clicks on entities and ticks. */
@Mixin(Player.class)
abstract class PlayerMixin implements MiningTarget {
    /** The block {@code getDestroySpeed} is being asked about, when it is one in the world. */
    @Unique
    @Nullable
    private BlockPos forgeweave$mining;

    @Override
    @Nullable
    public BlockPos forgeweave$mine(@Nullable BlockPos pos) {
        BlockPos before = forgeweave$mining;
        forgeweave$mining = pos;
        return before;
    }

    // ---------------------------------------------------------------- ticks

    @Inject(method = "tick", at = @At("HEAD"))
    private void forgeweave$tickStart(CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Pre((Player) (Object) this));
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void forgeweave$tickEnd(CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post((Player) (Object) this));
    }

    // ---------------------------------------------------------------- swings

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void forgeweave$attack(Entity target, CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (NeoForge.EVENT_BUS.post(new AttackEntityEvent(self, target)).isCanceled()) {
            ci.cancel();
            return;
        }
        ItemStack held = self.getMainHandItem();
        if (ItemHooks.answers(held) && held.getItem().onLeftClickEntity(held, self, target)) {
            ci.cancel();
        }
    }

    /** The third yes-or-no of the swing: after "at full strength" and "at a sprint" comes "critical". */
    @ModifyVariable(method = "attack", at = @At("STORE"), ordinal = 2)
    private boolean forgeweave$critical(boolean critical, Entity target, @Share("critical") LocalRef<CriticalHitEvent> shared) {
        CriticalHitEvent event = NeoForge.EVENT_BUS.post(
                new CriticalHitEvent((Player) (Object) this, target, critical ? 1.5F : 1.0F, critical));
        shared.set(event);
        return event.isCriticalHit();
    }

    @ModifyExpressionValue(method = "attack", at = @At(value = "CONSTANT", args = "floatValue=1.5"))
    private float forgeweave$criticalMultiplier(float multiplier, @Share("critical") LocalRef<CriticalHitEvent> shared) {
        CriticalHitEvent event = shared.get();
        // Untouched, the constant goes through, so a mod that changed it is still heard.
        return event == null || event.isVanillaCritical() && event.getDamageMultiplier() == 1.5F ? multiplier : event.getDamageMultiplier();
    }

    /** Vanilla only sweeps with its own swords. */
    @Definition(id = "SwordItem", type = SwordItem.class)
    @Expression("? instanceof SwordItem")
    @WrapOperation(method = "attack", at = @At("MIXINEXTRAS:EXPRESSION"))
    private boolean forgeweave$sweeps(Object item, Operation<Boolean> original) {
        ItemStack held = ((Player) (Object) this).getMainHandItem();
        return ItemHooks.answers(held) ? held.getItem().canPerformAction(held, ItemAbilities.SWORD_SWEEP) : original.call(item);
    }

    @WrapOperation(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;inflate(DDD)Lnet/minecraft/world/phys/AABB;"))
    private AABB forgeweave$sweepBox(AABB target, double x, double y, double z, Operation<AABB> original, @Local(argsOnly = true) Entity entity) {
        Player self = (Player) (Object) this;
        ItemStack held = self.getMainHandItem();
        return ItemHooks.answers(held) ? held.getItem().getSweepHitBox(held, self, entity) : original.call(target, x, y, z);
    }

    /** A sweep stops at 3 blocks in vanilla. With one of our items it goes as far as the player can hit. */
    @ModifyExpressionValue(method = "attack", at = @At(value = "CONSTANT", args = "doubleValue=9.0"))
    private double forgeweave$sweepReach(double vanilla) {
        Player self = (Player) (Object) this;
        return ItemHooks.answers(self.getMainHandItem()) ? Mth.square(self.entityInteractionRange()) : vanilla;
    }

    // ---------------------------------------------------------------- mining

    @ModifyReturnValue(method = "getDestroySpeed", at = @At("RETURN"))
    private float forgeweave$breakSpeed(float speed, BlockState state) {
        PlayerEvent.BreakSpeed event = NeoForge.EVENT_BUS.post(
                new PlayerEvent.BreakSpeed((Player) (Object) this, state, speed, forgeweave$mining));
        return event.isCanceled() ? -1.0F : event.getNewSpeed();
    }

    // ---------------------------------------------------------------- experience

    @Inject(method = "giveExperiencePoints", at = @At("HEAD"), cancellable = true)
    private void forgeweave$experience(int points, CallbackInfo ci, @Local(argsOnly = true) LocalIntRef amount) {
        PlayerXpEvent.XpChange event = NeoForge.EVENT_BUS.post(new PlayerXpEvent.XpChange((Player) (Object) this, amount.get()));
        if (event.isCanceled()) {
            ci.cancel();
        } else {
            amount.set(event.getAmount());
        }
    }

    // ---------------------------------------------------------------- clicks

    /** Past the spectator's early return. */
    @Inject(method = "interactOn", cancellable = true, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/entity/player/Player;getItemInHand(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;"))
    private void forgeweave$clickEntity(Entity target, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        PlayerInteractEvent.EntityInteract event = NeoForge.EVENT_BUS.post(
                new PlayerInteractEvent.EntityInteract((Player) (Object) this, hand, target));
        if (event.isCanceled()) {
            cir.setReturnValue(event.getCancellationResult());
        }
    }

    @Inject(method = "die", at = @At("HEAD"), cancellable = true)
    private void forgeweave$die(DamageSource source, CallbackInfo ci) {
        if (!((Object) this instanceof ServerPlayer) && GameHooks.death((Player) (Object) this, source)) {
            ci.cancel();
        }
    }
}
