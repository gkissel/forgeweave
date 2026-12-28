package dev.gkissel.forgeweave.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.fabric.item.ItemHooks;

@Mixin(GrindstoneMenu.class)
abstract class GrindstoneMenuMixin {

    /** Two of an item that does not combine are treated like two items without durability. */
    @WrapOperation(method = "mergeItems", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;isDamageableItem()Z"))
    private boolean forgeweave$combines(ItemStack stack, Operation<Boolean> original) {
        return original.call(stack) && (!ItemHooks.answers(stack) || stack.getItem().isCombineRepairable(stack));
    }
}
