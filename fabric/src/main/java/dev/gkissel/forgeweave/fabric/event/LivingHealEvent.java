package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.entity.LivingEntity;

/**
 * A living entity is about to be healed by something. Healing that comes from food or from time does not
 * count: vanilla 26.4 gave that a method of its own, and NeoForge posts nothing there either. Shared code
 * reaches it through {@code LivingEntityHealMixin}.
 */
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
