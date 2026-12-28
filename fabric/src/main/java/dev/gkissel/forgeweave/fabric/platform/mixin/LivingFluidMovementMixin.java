package dev.gkissel.forgeweave.fabric.platform.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.Fluid;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.gkissel.forgeweave.fabric.fluid.FluidType;

/** The other half of {@link FluidMovementMixin}: breath, and how players and mobs swim. */
@Mixin(LivingEntity.class)
abstract class LivingFluidMovementMixin {
    @Shadow
    protected boolean jumping;

    @Shadow
    protected abstract void jumpInLiquid(TagKey<Fluid> type);

    @Shadow
    public abstract boolean isAffectedByFluids();

    @ModifyExpressionValue(method = "baseTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;isEyeInFluid(Lnet/minecraft/tags/TagKey;)Z"))
    private boolean forgeweave$holdBreath(boolean underWater) {
        return underWater || ((LivingEntity) (Object) this).fluidInteraction.isEyeInOurs(FluidType::canDrown);
    }

    /** They carry a swimmer like water, not like lava, as on NeoForge 1.21.1 and 26.4.1. */
    @ModifyExpressionValue(method = {"shouldTravelInFluid", "travelInFluid"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isInWater()Z"))
    private boolean forgeweave$likeWater(boolean inWater) {
        return inWater || !((LivingEntity) (Object) this).isInLava() && ((LivingEntity) (Object) this).isInSmelteryFluid();
    }

    /** Deep enough to swim up in, from the ground or from the middle of it. */
    @Unique
    private boolean forgeweave$swimsUp() {
        LivingEntity self = (LivingEntity) (Object) this;
        return !self.isInWater() && !self.isInLava()
                && self.smelteryFluidHeight() > (self.onGround() ? self.getFluidJumpThreshold() : 0);
    }

    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;jumpFromGround()V"))
    private void forgeweave$noJump(LivingEntity self, Operation<Void> original) {
        if (!forgeweave$swimsUp()) {
            original.call(self);
        }
    }

    @Inject(method = "aiStep", at = @At(value = "INVOKE_STRING", args = "ldc=travel",
            target = "Lnet/minecraft/util/profiling/ProfilerFiller;push(Ljava/lang/String;)V"))
    private void forgeweave$swimUp(CallbackInfo info) {
        if (jumping && isAffectedByFluids() && forgeweave$swimsUp()) {
            jumpInLiquid(FluidTags.LAVA);
        }
    }
}
