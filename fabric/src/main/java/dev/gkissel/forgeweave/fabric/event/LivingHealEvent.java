package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.entity.LivingEntity;

/** A living entity is about to be healed, by something or by food and time. */
public final class LivingHealEvent extends LivingEvent implements ICancellableEvent {
    private float amount;

    public LivingHealEvent(LivingEntity entity, float amount) {
        super(entity);
        this.amount = amount;
    }

    public float getAmount() {
        return amount;
    }

    public void setAmount(float amount) {
        this.amount = amount;
    }
}
