package dev.gkissel.forgeweave.fabric.platform.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.Fluid;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.gkissel.forgeweave.fabric.fluid.FluidMovement;

/** Has every entity know how deep it is in our fluids, and has them push it. See {@link FluidMovement}. */
@Mixin(Entity.class)
abstract class EntityFluidMixin {
    @Shadow
    public float fallDistance;

    @Shadow
    public abstract boolean updateFluidHeightAndDoFluidPushing(TagKey<Fluid> fluids, double push);

    @Inject(method = "updateInWaterStateAndDoFluidPushing", at = @At("RETURN"), cancellable = true)
    private void forgeweave$ourFluids(CallbackInfoReturnable<Boolean> info) {
        boolean molten = updateFluidHeightAndDoFluidPushing(FluidMovement.MOLTEN, FluidMovement.MOLTEN_PUSH);
        boolean runny = updateFluidHeightAndDoFluidPushing(FluidMovement.RUNNY, FluidMovement.RUNNY_PUSH);
        if (molten || runny) {
            info.setReturnValue(true);
            fallDistance *= 0.5F; // like lava, little by little
        }
    }

    /** A swimmer out of the water is a crawler to the game, and slow. */
    @ModifyExpressionValue(method = "isVisuallyCrawling", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isInWater()Z"))
    private boolean forgeweave$isNoCrawler(boolean inWater) {
        return inWater || FluidMovement.inRunny((Entity) (Object) this);
    }

    @ModifyExpressionValue(method = "updateSwimming", at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isInWater()Z"),
            @At(value = "INVOKE", target = "Lnet/minecraft/world/level/material/FluidState;is(Lnet/minecraft/tags/TagKey;)Z")})
    private boolean forgeweave$swimsOn(boolean inWater) {
        return inWater || FluidMovement.inRunny((Entity) (Object) this);
    }

    @ModifyExpressionValue(method = "updateSwimming", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isUnderWater()Z"))
    private boolean forgeweave$divesIn(boolean underWater) {
        return underWater || ((Entity) (Object) this).isEyeInFluid(FluidMovement.RUNNY);
    }
}
