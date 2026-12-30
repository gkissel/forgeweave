package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.gkissel.forgeweave.fabric.event.BlowHolder;
import dev.gkissel.forgeweave.fabric.event.DamageContainer;
import dev.gkissel.forgeweave.fabric.event.GameHooks;
import dev.gkissel.forgeweave.fabric.item.ItemAbilities;
import dev.gkissel.forgeweave.fabric.item.ItemHooks;

/** {@link LivingEntityDamageMixin}'s hooks in the parts of a blow a player has a copy of, and the player's shield. */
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
        return blow == null ? left : GameHooks.settle(self, blow, damage, left);
    }

    @ModifyExpressionValue(method = "actuallyHurt", at = @At(value = "INVOKE", ordinal = 0, target = "Ljava/lang/Math;max(FF)F"))
    private float forgeweave$afterAbsorption(float left) {
        DamageContainer blow = ((BlowHolder) this).forgeweave$blow();
        if (blow != null) {
            blow.absorbed(left);
        }
        return left;
    }

    @Inject(method = "actuallyHurt", at = @At("RETURN"))
    private void forgeweave$landed(DamageSource source, float damage, CallbackInfo info) {
        GameHooks.landed((Player) (Object) this, ((BlowHolder) this).forgeweave$blow());
    }

    /** Vanilla only wears its own shield down. */
    @WrapOperation(method = "hurtCurrentlyUsedShield", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z"))
    private boolean forgeweave$ourShield(ItemStack used, Item shield, Operation<Boolean> original) {
        return ItemHooks.answers(used) ? used.canPerformAction(ItemAbilities.SHIELD_BLOCK) : original.call(used, shield);
    }

    /** And only takes its own down. The shield in use is the one an axe hit. */
    @WrapOperation(method = "disableShield", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemCooldowns;addCooldown(Lnet/minecraft/world/item/Item;I)V"))
    private void forgeweave$takeDown(ItemCooldowns cooldowns, Item shield, int ticks, Operation<Void> original) {
        ItemStack used = ((Player) (Object) this).getUseItem();
        original.call(cooldowns, ItemHooks.answers(used) && used.canPerformAction(ItemAbilities.SHIELD_BLOCK) ? used.getItem() : shield, ticks);
    }
}
