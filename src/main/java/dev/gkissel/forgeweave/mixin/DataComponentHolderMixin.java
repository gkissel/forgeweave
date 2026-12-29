package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.core.component.DataComponentHolder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.item.StoredAttributes;

/**
 * Shows our tools' and armor's attributes to a mod that reads the component off the stack ({@link StoredAttributes}).
 * NeoForge has an event for its own method only. The game reads components all the time, so everything but this one
 * type leaves at the first comparison.
 */
@Mixin(DataComponentHolder.class)
interface DataComponentHolderMixin {

    @ModifyReturnValue(method = {"get", "getOrDefault"}, at = @At("RETURN"))
    private Object forgeweave$ownAttributes(Object stored, DataComponentType<?> type) {
        return type == DataComponents.ATTRIBUTE_MODIFIERS && (Object) this instanceof ItemStack stack
                ? StoredAttributes.seen(stack, (ItemAttributeModifiers) stored) : stored;
    }
}
