package dev.gkissel.forgeweave.mixin;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import dev.gkissel.forgeweave.item.StoredAttributes;

/** Keeps a mod that puts back the attributes it read from fixing them on the stack ({@link StoredAttributes#toStore}). */
@Mixin(ItemStack.class)
abstract class ItemStackMixin {

    @ModifyVariable(method = "set(Lnet/minecraft/core/component/DataComponentType;Ljava/lang/Object;)Ljava/lang/Object;",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private Object forgeweave$ownAttributes(Object value, DataComponentType<?> type) {
        return type == DataComponents.ATTRIBUTE_MODIFIERS
                ? StoredAttributes.toStore((ItemStack) (Object) this, (ItemAttributeModifiers) value) : value;
    }
}
