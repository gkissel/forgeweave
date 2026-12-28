package dev.gkissel.forgeweave.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Vanilla's own movement in water, for {@code SmelteryFluidType}. An access transformer cannot open this
 * method, because the turtle, the drowned and other swimmers override it with their own protected one.
 */
@Mixin(LivingEntity.class)
public interface LivingEntityInvoker {
    @Invoker("travelInWater")
    void forgeweave$travelInWater(Vec3 input, double gravity, boolean isFalling, double oldY);
}
