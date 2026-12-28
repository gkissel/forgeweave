package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.fabric.item.ItemHooks;

@Mixin(PiglinAi.class)
abstract class PiglinAiMixin {
    @ModifyReturnValue(method = "isWearingGold", at = @At("RETURN"))
    private static boolean forgeweave$safe(boolean gold, LivingEntity wearer) {
        if (!gold) {
            for (ItemStack worn : wearer.getArmorSlots()) {
                if (ItemHooks.answers(worn) && worn.getItem().makesPiglinsNeutral(worn, wearer)) {
                    return true;
                }
            }
        }
        return gold;
    }
}
