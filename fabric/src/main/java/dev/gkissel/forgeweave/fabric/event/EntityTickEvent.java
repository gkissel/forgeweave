package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.entity.Entity;

/** Any entity's tick on a server. An entity that rides another one is not covered. */
public abstract class EntityTickEvent extends EntityEvent {
    protected EntityTickEvent(Entity entity) {
        super(entity);
    }

    /** Canceled, the entity skips this tick. */
    public static final class Pre extends EntityTickEvent implements ICancellableEvent {
        public Pre(Entity entity) {
            super(entity);
        }
    }
}
