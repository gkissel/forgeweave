package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.entity.LivingEntity;

/** A living entity is about to be pushed. Its knockback resistance comes off afterwards. */
public final class LivingKnockBackEvent extends LivingEvent implements ICancellableEvent {
    private final float originalStrength;
    private float strength;
    private double ratioX;
    private double ratioZ;

    public LivingKnockBackEvent(LivingEntity entity, float strength, double ratioX, double ratioZ) {
        super(entity);
        this.originalStrength = strength;
        this.strength = strength;
        this.ratioX = ratioX;
        this.ratioZ = ratioZ;
    }

    public float getOriginalStrength() {
        return originalStrength;
    }

    public float getStrength() {
        return strength;
    }

    public void setStrength(float strength) {
        this.strength = strength;
    }

    public double getRatioX() {
        return ratioX;
    }

    public void setRatioX(double ratioX) {
        this.ratioX = ratioX;
    }

    public double getRatioZ() {
        return ratioZ;
    }

    public void setRatioZ(double ratioZ) {
        this.ratioZ = ratioZ;
    }
}
