package dev.gkissel.forgeweave.fabric.platform.mixin;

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
    public abstract boolean updateFluidHeightAndDoFluidPushing(TagKey<Fluid> fluids, double push);

    @Inject(method = "updateInWaterStateAndDoFluidPushing", at = @At("RETURN"), cancellable = true)
    private void forgeweave$ourFluids(CallbackInfoReturnable<Boolean> info) {
        boolean molten = updateFluidHeightAndDoFluidPushing(FluidMovement.MOLTEN, FluidMovement.MOLTEN_PUSH);
        boolean runny = updateFluidHeightAndDoFluidPushing(FluidMovement.RUNNY, FluidMovement.RUNNY_PUSH);
        if (molten || runny) {
            info.setReturnValue(true);
        }
    }
}
