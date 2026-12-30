package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.core.Holder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.fabric.item.ItemHooks;

/** Lets an item have more enchantments in play than it has stored, and its own worth at the table. */
@Mixin(EnchantmentHelper.class)
abstract class EnchantmentHelperMixin {
    @ModifyReturnValue(method = "getItemEnchantmentLevel", at = @At("RETURN"))
    private static int forgeweave$level(int own, Holder<Enchantment> enchantment, ItemStack piece) {
        return ItemHooks.enchantmentLevel(piece, enchantment, own);
    }

    @ModifyExpressionValue(method = {
            "runIterationOnItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/enchantment/EnchantmentHelper$EnchantmentVisitor;)V",
            "hasTag"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getOrDefault(Lnet/minecraft/core/component/DataComponentType;Ljava/lang/Object;)Ljava/lang/Object;"))
    private static Object forgeweave$all(Object own, @Local(argsOnly = true) ItemStack stack) {
        return ItemHooks.enchantments(stack, (ItemEnchantments) own);
    }

    /** The same walk for a worn item. The component can be missing here. */
    @ModifyExpressionValue(method = "runIterationOnItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/enchantment/EnchantmentHelper$EnchantmentInSlotVisitor;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;get(Lnet/minecraft/core/component/DataComponentType;)Ljava/lang/Object;"))
    private static Object forgeweave$allWorn(Object own, @Local(argsOnly = true) ItemStack stack) {
        return ItemHooks.answers(stack) ? ItemHooks.enchantments(stack, own == null ? ItemEnchantments.EMPTY : (ItemEnchantments) own) : own;
    }

    @WrapOperation(method = {"getEnchantmentCost", "selectEnchantment"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/Item;getEnchantmentValue()I"))
    private static int forgeweave$worth(Item item, Operation<Integer> original, @Local(argsOnly = true) ItemStack stack) {
        return ItemHooks.answers(stack) ? item.getEnchantmentValue(stack) : original.call(item);
    }
}
