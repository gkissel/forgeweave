package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.fabric.item.ItemHooks;
import dev.gkissel.forgeweave.item.StoredAttributes;

/**
 * Gives the game the attributes that count: what is really stored on the stack, else the item's. The game reads
 * them off the component, as other mods do, and those get another answer from our stacks ({@link StoredAttributes}).
 */
@Mixin(ItemStack.class)
abstract class ItemStackExtensionMixin {

    @WrapOperation(method = {
            "forEachModifier(Lnet/minecraft/world/entity/EquipmentSlotGroup;Ljava/util/function/BiConsumer;)V",
            "forEachModifier(Lnet/minecraft/world/entity/EquipmentSlot;Ljava/util/function/BiConsumer;)V"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getOrDefault(Lnet/minecraft/core/component/DataComponentType;Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object forgeweave$reallyStored(ItemStack stack, DataComponentType<?> type, Object fallback, Operation<Object> read) {
        return StoredAttributes.isOurs(stack) ? stack.getAttributeModifiers()
                : ItemHooks.attributes(stack, (ItemAttributeModifiers) read.call(stack, type, fallback));
    }
}
