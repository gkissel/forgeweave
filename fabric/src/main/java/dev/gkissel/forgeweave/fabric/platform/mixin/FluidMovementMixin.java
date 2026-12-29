package dev.gkissel.forgeweave.fabric.platform.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.gkissel.forgeweave.fabric.fluid.FluidCurrents;

/**
 * What our fluids do to anything in them. Up to 26.3 the game's movement code asks for water and for lava by
 * name and takes every other fluid for air.
 */
@Mixin(Entity.class)
abstract class FluidMovementMixin {
    @Shadow
    public double fallDistance;

    @Inject(method = "updateFluidInteraction", at = @At("RETURN"))
    private void forgeweave$push(CallbackInfoReturnable<Boolean> info) {
        Entity self = (Entity) (Object) this;
        if (self.isPushedByFluid() && self.fluidInteraction instanceof FluidCurrents currents) {
            currents.forgeweave$push(self);
        }
    }

    /** A fall slows down in them like in lava. */
    @Inject(method = "baseTick", at = @At("TAIL"))
    private void forgeweave$breakFall(CallbackInfo info) {
        if (fallDistance > 0 && ((Entity) (Object) this).isInSmelteryFluid()) {
            fallDistance *= 0.5;
        }
    }

    @ModifyReturnValue(method = "isInLiquid", at = @At("RETURN"))
    private boolean forgeweave$isInLiquid(boolean known) {
        return known || ((Entity) (Object) this).isInSmelteryFluid();
    }

    @ModifyExpressionValue(method = "updateSwimming", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isInWater()Z"))
    private boolean forgeweave$swim(boolean inWater) {
        return inWater || ((Entity) (Object) this).isInSwimmableFluid();
    }

    @ModifyExpressionValue(method = "updateSwimming", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isUnderWater()Z"))
    private boolean forgeweave$dive(boolean underWater) {
        return underWater || ((Entity) (Object) this).isEyeInSwimmableFluid();
    }

    @ModifyExpressionValue(method = "updateSwimming", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/material/FluidState;is(Lnet/minecraft/tags/TagKey;)Z"))
    private boolean forgeweave$feetIn(boolean water) {
        return water || ((Entity) (Object) this).isInSwimmableFluid();
    }

    /** A swimmer out of the water is a crawler to the game, and slow. */
    @ModifyExpressionValue(method = "isVisuallyCrawling", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isInWater()Z"))
    private boolean forgeweave$isNoCrawler(boolean inWater) {
        return inWater || ((Entity) (Object) this).isInSwimmableFluid();
    }
}
