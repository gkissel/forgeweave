package dev.gkissel.forgeweave.fabric.platform.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.entity.item.ItemEntity;

import dev.gkissel.forgeweave.fabric.fluid.InOurFluids;

/** Dropped items float up in our fluids as in water. The first question {@code tick} asks about fluids is whether that is so. */
@Mixin(ItemEntity.class)
abstract class ItemFluidMovementMixin {
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/world/entity/item/ItemEntity;isInWater()Z"))
    private boolean forgeweave$likeWater(boolean inWater) {
        return inWater || InOurFluids.depth((ItemEntity) (Object) this) > 0;
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/entity/item/ItemEntity;getFluidHeight(Lnet/minecraft/tags/TagKey;)D"))
    private double forgeweave$depth(double water) {
        return Math.max(water, InOurFluids.depth((ItemEntity) (Object) this));
    }
}
