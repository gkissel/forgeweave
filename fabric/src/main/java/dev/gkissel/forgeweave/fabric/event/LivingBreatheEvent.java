package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.entity.LivingEntity;

/** Something alive is about to breathe, on both sides. What fluids it is in is known, and it has not moved yet. */
public final class LivingBreatheEvent extends LivingEvent {
    public LivingBreatheEvent(LivingEntity entity) {
        super(entity);
    }
}
