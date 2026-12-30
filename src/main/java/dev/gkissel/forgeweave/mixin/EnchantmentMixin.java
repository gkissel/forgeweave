package dev.gkissel.forgeweave.mixin;

import java.util.Map;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.tool.ReplacedGear;

/**
 * Looting reads its level from this map. The priority puts this behind Better Combat, which adds the off-hand item
 * to it for an off-hand hit.
 */
@Mixin(value = Enchantment.class, priority = 1100)
abstract class EnchantmentMixin {
    @ModifyReturnValue(method = "getSlotItems", at = @At("RETURN"))
    private Map<EquipmentSlot, ItemStack> forgeweave$noLevelsFromReplacedGear(Map<EquipmentSlot, ItemStack> items, LivingEntity holder) {
        items.values().removeIf(stack -> ReplacedGear.blocks(holder, stack));
        return items;
    }
}
