package dev.gkissel.forgeweave.mixin;

import java.util.function.BiConsumer;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.tool.ReplacedGear;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;

/**
 * What {@link ReplacedGear} takes from a held item in code that players share with mobs, what leather plating keeps away, and the way in for
 * {@code Trait#harmfulEffectCut}: NeoForge's effect events cannot replace the effect. That one changes the
 * argument at the head of the method and takes no instruction from another mod.
 */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {

    /** Damage, attack speed, Efficiency. */
    @WrapOperation(method = "collectEquipmentChanges", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;forEachModifier(Lnet/minecraft/world/entity/EquipmentSlot;Ljava/util/function/BiConsumer;)V"))
    private void forgeweave$noModifiersFromReplacedGear(ItemStack stack, EquipmentSlot slot, BiConsumer<?, ?> add, Operation<Void> original) {
        if (!ReplacedGear.blocks((LivingEntity) (Object) this, stack)) {
            original.call(stack, slot, add);
        }
    }

    /** For mods that start the use themselves. The game's own way in is {@code ItemStack#use}. */
    @Inject(method = "startUsingItem", at = @At("HEAD"), cancellable = true)
    private void forgeweave$replacedGearIsNotUsed(InteractionHand hand, CallbackInfo callback) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (ReplacedGear.blocks(self, self.getItemInHand(hand))) {
            callback.cancel();
        }
    }

    /** What a hit reaches and how long it keeps a shield down. */
    @ModifyReturnValue(method = "getActiveItem", at = @At("RETURN"))
    private ItemStack forgeweave$noReplacedActiveItem(ItemStack active) {
        return ReplacedGear.usable((LivingEntity) (Object) this, active);
    }

    /** A dispenser asks this before it dresses somebody, and drops the item when the answer is no. */
    @ModifyReturnValue(method = "canEquipWithDispenser", at = @At("RETURN"))
    private boolean forgeweave$notDressedByDispensers(boolean canEquip, ItemStack stack) {
        return canEquip && !ReplacedGear.blocks((LivingEntity) (Object) this, stack);
    }

    /** Vanilla asks an item tag, and our leather plating is not an item ({@link ArmorPieceItem#isLeatherPlated}). */
    @ModifyReturnValue(method = "canFreeze", at = @At("RETURN"))
    private boolean forgeweave$leatherPlatingKeepsWarm(boolean freezes) {
        if (freezes) {
            for (EquipmentSlot slot : EquipmentSlotGroup.ARMOR) {
                if (ArmorPieceItem.isLeatherPlated(((LivingEntity) (Object) this).getItemBySlot(slot))) {
                    return false;
                }
            }
        }
        return freezes;
    }

    @ModifyVariable(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            at = @At("HEAD"), argsOnly = true)
    private MobEffectInstance forgeweave$shortenHarmful(MobEffectInstance effect, MobEffectInstance unused, Entity source) {
        return ForgeweaveTraits.shortenHarmful((LivingEntity) (Object) this, effect);
    }
}
