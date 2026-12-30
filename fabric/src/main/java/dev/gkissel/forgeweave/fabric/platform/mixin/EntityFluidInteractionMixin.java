package dev.gkissel.forgeweave.fabric.platform.mixin;

import java.util.IdentityHashMap;
import java.util.Map;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.level.material.Fluid;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.gkissel.forgeweave.fabric.fluid.BaseFlowingFluid;
import dev.gkissel.forgeweave.fabric.fluid.FluidCurrents;
import dev.gkissel.forgeweave.fabric.fluid.FluidType;

/** Adds up the current of each of our fluids too, which the game does for water and lava. */
@Mixin(EntityFluidInteraction.class)
abstract class EntityFluidInteractionMixin implements FluidCurrents {
    @Unique
    private final Map<FluidType, EntityFluidInteraction.CurrentAccumulator> forgeweave$currents = new IdentityHashMap<>(0);

    @Inject(method = "update", at = @At("HEAD"))
    private void forgeweave$start(Entity entity, boolean ignoreCurrent, CallbackInfoReturnable<Boolean> info) {
        forgeweave$currents.values().forEach(EntityFluidInteraction.CurrentAccumulator::reset);
    }

    @ModifyReturnValue(method = "getCurrentAccumulatorFor", at = @At("RETURN"))
    private EntityFluidInteraction.CurrentAccumulator forgeweave$ours(EntityFluidInteraction.CurrentAccumulator current, Holder<Fluid> fluid) {
        return current == null && fluid.value() instanceof BaseFlowingFluid ours
                ? forgeweave$currents.computeIfAbsent(ours.type(), type -> new EntityFluidInteraction.CurrentAccumulator()) : current;
    }

    @Override
    public void forgeweave$push(Entity entity) {
        forgeweave$currents.forEach((type, current) -> current.applyTo(entity, type.motionScale()));
    }
}
