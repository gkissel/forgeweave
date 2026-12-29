package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.item.StoredAttributes;

/**
 * Leaves the game's own way to our stacks' attributes as it is: what is really stored, else the item's
 * ({@link StoredAttributes}). NeoForge has a method for it in an interface of its own. Here the game reads the
 * component where it walks through the modifiers, and {@code fabric.mixin.ItemStackMixin} asks the item there.
 */
@Mixin(ItemStack.class)
abstract class ItemStackExtensionMixin {

    @WrapOperation(method = {
            "forEachModifier(Lnet/minecraft/world/entity/EquipmentSlotGroup;Lorg/apache/commons/lang3/function/TriConsumer;)V",
            "forEachModifier(Lnet/minecraft/world/entity/EquipmentSlot;Ljava/util/function/BiConsumer;)V"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getOrDefault(Lnet/minecraft/core/component/DataComponentType;Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object forgeweave$reallyStored(ItemStack stack, DataComponentType<?> type, Object fallback, Operation<Object> read) {
        if (!StoredAttributes.isOurs(stack)) {
            return read.call(stack, type, fallback);
        }
        Object stored = stack.getComponents().get(type);
        return stored == null ? fallback : stored;
    }
}
