package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * A blow is about to land: the target is not immune, and nothing has been taken off the damage yet. If it
 * is canceled the blow never happened, so it neither hurts nor starts the damage cooldown.
 */
public final class LivingIncomingDamageEvent extends LivingEvent implements ICancellableEvent {
    private final DamageContainer container;

    public LivingIncomingDamageEvent(LivingEntity entity, DamageContainer container) {
        super(entity);
        this.container = container;
    }

    public DamageContainer getContainer() {
        return container;
    }

    public DamageSource getSource() {
        return container.getSource();
    }

    public float getAmount() {
        return container.getNewDamage();
    }

    public float getOriginalAmount() {
        return container.getOriginalDamage();
    }

    public void setAmount(float amount) {
        container.setNewDamage(amount);
    }

    /** Changes what armor takes off this blow. Functions run in the order they were added. */
    public void addReductionModifier(DamageContainer.Reduction type, DamageContainer.IReductionFunction function) {
        container.addModifier(type, function);
    }

    /** How long the damage cooldown this blow starts lasts. Ignored when it lands during one. */
    public void setInvulnerabilityTicks(int ticks) {
        container.cooldownTicks = ticks;
    }
}
