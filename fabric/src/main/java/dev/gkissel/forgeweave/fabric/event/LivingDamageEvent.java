package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/** A blow has been through armor, Resistance and Protection. */
public abstract class LivingDamageEvent extends LivingEvent {
    final DamageContainer container;

    protected LivingDamageEvent(LivingEntity entity, DamageContainer container) {
        super(entity);
        this.container = container;
    }

    public DamageSource getSource() {
        return container.getSource();
    }

    public float getOriginalDamage() {
        return container.getOriginalDamage();
    }

    /** Before absorption hearts and health pay for it. */
    public static final class Pre extends LivingDamageEvent {
        public Pre(LivingEntity entity, DamageContainer container) {
            super(entity, container);
        }

        public DamageContainer getContainer() {
            return container;
        }

        public float getNewDamage() {
            return container.getNewDamage();
        }

        public void setNewDamage(float damage) {
            container.setNewDamage(damage);
        }
    }

    /** After all of it, knockback and death included. */
    public static final class Post extends LivingDamageEvent {
        public Post(LivingEntity entity, DamageContainer container) {
            super(entity, container);
        }

        /** What absorption and health paid together. */
        public float getInflictedDamage() {
            return container.inflicted;
        }

        /** What health paid. */
        public float getHealthDamage() {
            return container.getNewDamage();
        }

        public float getBlockedDamage() {
            return container.getBlockedDamage();
        }
    }
}
