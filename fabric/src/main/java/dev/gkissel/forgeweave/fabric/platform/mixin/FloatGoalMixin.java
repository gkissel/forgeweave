package dev.gkissel.forgeweave.fabric.platform.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.FloatGoal;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import dev.gkissel.forgeweave.fabric.fluid.FluidMovement;

/** Has mobs keep their heads out of the fluids one can swim in. In the molten ones they sink. */
@Mixin(FloatGoal.class)
abstract class FloatGoalMixin {
    @Shadow
    @Final
    private Mob mob;

    @ModifyReturnValue(method = "canUse", at = @At("RETURN"))
    private boolean forgeweave$floats(boolean floats) {
        return floats || mob.getFluidHeight(FluidMovement.RUNNY) > mob.getFluidJumpThreshold();
    }
}
