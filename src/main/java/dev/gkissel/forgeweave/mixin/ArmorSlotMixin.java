package dev.gkissel.forgeweave.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.tool.ReplacedGear;

/** Keeps armor that {@link ReplacedGear} blocks out of the armor slots of the inventory screens. */
@Mixin(targets = "net.minecraft.world.inventory.ArmorSlot")
abstract class ArmorSlotMixin {
    @Shadow
    @Final
    private LivingEntity owner;

    @ModifyReturnValue(method = "mayPlace", at = @At("RETURN"))
    private boolean forgeweave$refuseReplacedArmor(boolean allowed, ItemStack stack) {
        return allowed && !ReplacedGear.blocks(owner, stack);
    }
}
