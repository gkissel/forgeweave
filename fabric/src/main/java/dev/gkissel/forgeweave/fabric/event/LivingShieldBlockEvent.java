package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * A blow that does damage reaches someone, and either a raised shield covers them or it does not. This comes
 * before the shield wears and before the attacker's weapon can take it down.
 */
public final class LivingShieldBlockEvent extends LivingEvent {
    private final DamageContainer container;
    private final boolean originalBlocked;
    private final float originalBlockedDamage;
    private boolean blocked;
    private float blockedDamage;
    private float shieldDamage = -1.0F;

    public LivingShieldBlockEvent(LivingEntity entity, DamageContainer container, boolean blocked) {
        super(entity);
        this.container = container;
        this.originalBlocked = blocked;
        this.blocked = blocked;
        this.originalBlockedDamage = container.getNewDamage();
        this.blockedDamage = originalBlockedDamage;
    }

    public DamageContainer getDamageContainer() {
        return container;
    }

    public DamageSource getDamageSource() {
        return container.getSource();
    }

    /** Whether a shield is in the way. */
    public boolean getOriginalBlock() {
        return originalBlocked;
    }

    public float getOriginalBlockedDamage() {
        return originalBlockedDamage;
    }

    public boolean getBlocked() {
        return blocked;
    }

    public void setBlocked(boolean blocked) {
        this.blocked = blocked;
    }

    public float getBlockedDamage() {
        return blockedDamage;
    }

    /** No more than the blow is worth can be blocked. */
    public void setBlockedDamage(float blockedDamage) {
        this.blockedDamage = Math.clamp(blockedDamage, 0.0F, originalBlockedDamage);
    }

    /** The blow the shield wears by: all of it, however much was blocked, unless a listener said otherwise. */
    public float shieldDamage() {
        return !blocked ? 0.0F : shieldDamage >= 0.0F ? shieldDamage : originalBlockedDamage;
    }

    public void setShieldDamage(float damage) {
        shieldDamage = damage;
    }
}
