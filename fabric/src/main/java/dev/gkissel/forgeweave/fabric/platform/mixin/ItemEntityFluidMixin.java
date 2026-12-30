package dev.gkissel.forgeweave.fabric.platform.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.minecraft.world.entity.item.ItemEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.fabric.fluid.FluidMovement;

/** Has dropped items float in our fluids as they do in water. */
@Mixin(ItemEntity.class)
abstract class ItemEntityFluidMixin {
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/ItemEntity;isInWater()Z"))
    private boolean forgeweave$floats(boolean inWater) {
        return inWater || FluidMovement.in((ItemEntity) (Object) this);
    }

    /** Ordinal 1 is lava. */
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/entity/item/ItemEntity;getFluidHeight(Lnet/minecraft/tags/TagKey;)D"))
    private double forgeweave$depth(double water) {
        return Math.max(water, FluidMovement.depth((ItemEntity) (Object) this));
    }
}
