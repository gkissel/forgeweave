package dev.gkissel.forgeweave.fabric.fluid;

import net.minecraft.world.entity.Entity;

/** The currents of our fluids around an entity. */
public interface FluidCurrents {
    /** Pushes the entity along with them. */
    void forgeweave$push(Entity entity);
}
