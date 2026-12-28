package dev.gkissel.forgeweave.fluid;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.fluids.FluidType;

import dev.gkissel.forgeweave.mixin.LivingEntityInvoker;

/**
 * The {@link FluidType} of every fluid Forgeweave adds. Players and mobs sink, walk and swim up in them as in
 * water, which is what NeoForge does with a mod's fluid on Minecraft 1.21.1 and 26.4.1.
 *
 * <p>On 26.1 to 26.3 NeoForge leaves anything alive standing still in a mod's fluid unless the fluid moves it
 * itself. {@code FluidMovementGameTests} compares each of these fluids with water.
 */
class SmelteryFluidType extends FluidType {
    SmelteryFluidType(Properties properties) {
        super(properties);
    }

    @Override
    public boolean move(LivingEntity entity, Vec3 movementVector, double gravity) {
        ((LivingEntityInvoker) entity).forgeweave$travelInWater(movementVector, gravity,
                entity.getDeltaMovement().y <= 0.0D, entity.getY());
        return true;
    }
}
