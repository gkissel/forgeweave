package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * A raised shield faces a blow. This comes before the shield wears and before the attacker's weapon can
 * disable it. A blow the shield does not cover, one from behind say, comes through with 0 damage blocked.
 */
public final class LivingShieldBlockEvent extends LivingEvent {
    private final DamageContainer container;
    private final float originalBlocked;
    private float blockedDamage;
    private boolean blocked = true;

    public LivingShieldBlockEvent(LivingEntity entity, DamageContainer container, float blockedDamage) {
        super(entity);
        this.container = container;
        this.originalBlocked = blockedDamage;
        this.blockedDamage = blockedDamage;
    }

    public DamageContainer getDamageContainer() {
        return container;
    }

    public DamageSource getDamageSource() {
        return container.getSource();
    }

    public boolean getOriginalBlock() {
        return true;
    }

    public float getOriginalBlockedDamage() {
        return originalBlocked;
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

    public void setBlockedDamage(float blockedDamage) {
        this.blockedDamage = blockedDamage;
    }
}
