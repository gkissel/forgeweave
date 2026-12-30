package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.gkissel.forgeweave.tool.ReplacedGear;

/** Enchantments on gear that {@link ReplacedGear} blocks do nothing for the player who holds or wears it. */
@Mixin(EnchantmentHelper.class)
abstract class EnchantmentHelperMixin {

    /**
     * Only what the player holds or wears right now. A trident thrown before the option came on passes itself here
     * with the player who threw it, and finishes its flight as it was.
     */
    @Inject(method = "runIterationOnItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/enchantment/EnchantmentHelper$EnchantmentInSlotVisitor;)V",
            at = @At("HEAD"), cancellable = true)
    private static void forgeweave$skipReplacedGear(ItemStack stack, EquipmentSlot slot, LivingEntity holder,
            EnchantmentHelper.EnchantmentInSlotVisitor visitor, CallbackInfo callback) {
        if (holder.getItemBySlot(slot) == stack && ReplacedGear.blocks(holder, stack)) {
            callback.cancel();
        }
    }

    /** Mending's pick. */
    @WrapOperation(method = "getRandomItemWith", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack forgeweave$noMending(LivingEntity holder, EquipmentSlot slot, Operation<ItemStack> original) {
        return ReplacedGear.usable(holder, original.call(holder, slot));
    }
}
