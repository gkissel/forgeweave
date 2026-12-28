package dev.gkissel.forgeweave.fabric.event;

import org.jspecify.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** Something about one living entity. */
public abstract class LivingEvent extends EntityEvent {
    protected LivingEvent(LivingEntity entity) {
        super(entity);
    }

    @Override
    public LivingEntity getEntity() {
        return (LivingEntity) super.getEntity();
    }

    /** It has jumped: its upward speed is already set. */
    public static final class LivingJumpEvent extends LivingEvent {
        public LivingJumpEvent(LivingEntity entity) {
            super(entity);
        }
    }

    /** How visible it is to someone looking for it, after what vanilla takes off and before the final limits. */
    public static final class LivingVisibilityEvent extends LivingEvent {
        @Nullable
        private final Entity looking;
        private double modifier;

        public LivingVisibilityEvent(LivingEntity entity, @Nullable Entity looking, double modifier) {
            super(entity);
            this.looking = looking;
            this.modifier = modifier;
        }

        @Nullable
        public Entity getLookingEntity() {
            return looking;
        }

        public double getVisibilityModifier() {
            return modifier;
        }

        public void modifyVisibility(double factor) {
            modifier *= factor;
        }
    }
}
