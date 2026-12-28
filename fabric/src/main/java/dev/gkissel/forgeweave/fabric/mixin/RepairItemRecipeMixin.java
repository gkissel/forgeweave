package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RepairItemRecipe;

import dev.gkissel.forgeweave.fabric.item.ItemHooks;

@Mixin(RepairItemRecipe.class)
abstract class RepairItemRecipeMixin {

    @ModifyReturnValue(method = "canCombine", at = @At("RETURN"))
    private static boolean forgeweave$combines(boolean combines, ItemStack first, ItemStack second) {
        return combines && (!ItemHooks.answers(first) || first.getItem().isCombineRepairable(first));
    }
}
