package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.fabric.item.ItemHooks;

@Mixin(PiglinAi.class)
abstract class PiglinAiMixin {

    @WrapOperation(method = "isWearingSafeArmor", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/tags/TagKey;)Z"))
    private static boolean forgeweave$safe(ItemStack worn, TagKey<Item> safe, Operation<Boolean> original, @Local(argsOnly = true) LivingEntity wearer) {
        return original.call(worn, safe) || ItemHooks.answers(worn) && worn.getItem().makesPiglinsNeutral(worn, wearer);
    }
}
