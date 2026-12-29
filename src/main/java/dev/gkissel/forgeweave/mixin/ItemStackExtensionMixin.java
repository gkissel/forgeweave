package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.common.extensions.IItemStackExtension;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.item.StoredAttributes;

/**
 * Leaves the game's own way to our stacks' attributes as it is: what is really stored, else the item's
 * ({@link StoredAttributes}).
 */
@Mixin(value = IItemStackExtension.class, remap = false)
interface ItemStackExtensionMixin {

    @WrapOperation(method = "getAttributeModifiers", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;getOrDefault(Lnet/minecraft/core/component/DataComponentType;Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object forgeweave$reallyStored(ItemStack stack, DataComponentType<?> type, Object fallback, Operation<Object> read) {
        if (!StoredAttributes.isOurs(stack)) {
            return read.call(stack, type, fallback);
        }
        Object stored = stack.getComponents().get(type);
        return stored == null ? fallback : stored;
    }
}
