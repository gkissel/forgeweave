package dev.gkissel.forgeweave.fabric.platform.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.entity.LivingEntity;

import dev.gkissel.forgeweave.fabric.fluid.InOurFluids;

/** Players and mobs move in our fluids as in water. */
@Mixin(LivingEntity.class)
abstract class LivingFluidMovementMixin {
    @ModifyExpressionValue(method = "travelInFluid", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isInWater()Z"))
    private boolean forgeweave$likeWater(boolean inWater) {
        return inWater || InOurFluids.depth((LivingEntity) (Object) this) > 0;
    }
}
