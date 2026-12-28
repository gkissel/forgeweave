package dev.gkissel.forgeweave.fabric.platform.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.minecraft.world.entity.item.ItemEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A dropped item floats up in our fluids as it does in water. */
@Mixin(ItemEntity.class)
abstract class ItemFluidMovementMixin {
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/world/entity/item/ItemEntity;isInWater()Z"))
    private boolean forgeweave$floats(boolean inWater) {
        return inWater || ((ItemEntity) (Object) this).isInSmelteryFluid();
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/entity/item/ItemEntity;getFluidHeight(Lnet/minecraft/tags/TagKey;)D"))
    private double forgeweave$depth(double water) {
        return Math.max(water, ((ItemEntity) (Object) this).smelteryFluidHeight());
    }
}
