package dev.gkissel.forgeweave.fabric.platform.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.fabric.fluid.FluidMovement;

/** Has whatever lives wade, jump, sink and drown in our fluids as it does in water. */
@Mixin(LivingEntity.class)
abstract class LivingEntityFluidMixin {
    @ModifyExpressionValue(method = {"travel", "aiStep"}, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/entity/LivingEntity;isInWater()Z"))
    private boolean forgeweave$wades(boolean inWater) {
        return inWater || FluidMovement.in((LivingEntity) (Object) this);
    }

    /** How deep it is, for a jump. Ordinal 0 is lava. */
    @ModifyExpressionValue(method = "aiStep", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/world/entity/LivingEntity;getFluidHeight(Lnet/minecraft/tags/TagKey;)D"))
    private double forgeweave$depth(double water) {
        return Math.max(water, FluidMovement.depth((LivingEntity) (Object) this));
    }

    @ModifyExpressionValue(method = "baseTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;isEyeInFluid(Lnet/minecraft/tags/TagKey;)Z"))
    private boolean forgeweave$holdsItsBreath(boolean underWater) {
        return underWater || ((LivingEntity) (Object) this).isEyeInFluid(FluidMovement.RUNNY);
    }

    /** Nobody drowns in molten metal, but nobody gets their breath back in it either. */
    @WrapOperation(method = "baseTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;increaseAirSupply(I)I"))
    private int forgeweave$noBreath(LivingEntity self, int air, Operation<Integer> original) {
        return self.isEyeInFluid(FluidMovement.MOLTEN) ? air : original.call(self, air);
    }

    /** What breathes water, and what does not breathe, still drowns in blood. NeoForge has it so. */
    @ModifyExpressionValue(method = "baseTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;canBreatheUnderwater()Z"))
    private boolean forgeweave$onlyWater(boolean breathes) {
        LivingEntity self = (LivingEntity) (Object) this;
        return breathes && (self.isEyeInFluid(FluidTags.WATER) || !self.isEyeInFluid(FluidMovement.RUNNY));
    }
}
