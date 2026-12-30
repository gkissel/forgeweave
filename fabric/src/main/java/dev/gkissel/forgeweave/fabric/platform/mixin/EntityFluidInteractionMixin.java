package dev.gkissel.forgeweave.fabric.platform.mixin;

import java.util.IdentityHashMap;
import java.util.Map;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.level.material.Fluid;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.gkissel.forgeweave.fabric.fluid.BaseFlowingFluid;
import dev.gkissel.forgeweave.fabric.fluid.FluidTrackers;
import dev.gkissel.forgeweave.fabric.fluid.FluidType;

/** Keeps track of each of our fluids too, which the game does for water and lava. */
@Mixin(EntityFluidInteraction.class)
abstract class EntityFluidInteractionMixin implements FluidTrackers {
    @Unique
    private final Map<FluidType, EntityFluidInteraction.Tracker> forgeweave$trackers = new IdentityHashMap<>(0);

    @Inject(method = "update", at = @At("HEAD"))
    private void forgeweave$start(Entity entity, boolean ignoreCurrent, CallbackInfo info) {
        forgeweave$trackers.values().forEach(EntityFluidInteraction.Tracker::reset);
    }

    @ModifyReturnValue(method = "getTrackerFor", at = @At("RETURN"))
    private EntityFluidInteraction.Tracker forgeweave$ours(EntityFluidInteraction.Tracker tracker, Fluid fluid) {
        return tracker == null && fluid instanceof BaseFlowingFluid ours
                ? forgeweave$trackers.computeIfAbsent(ours.type(), type -> new EntityFluidInteraction.Tracker()) : tracker;
    }

    @Override
    public Map<FluidType, EntityFluidInteraction.Tracker> forgeweave$trackers() {
        return forgeweave$trackers;
    }
}
