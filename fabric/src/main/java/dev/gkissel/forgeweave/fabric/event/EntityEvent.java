package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.entity.Entity;

/** Something about one entity. */
public abstract class EntityEvent extends Event {
    private final Entity entity;

    protected EntityEvent(Entity entity) {
        this.entity = entity;
    }

    public Entity getEntity() {
        return entity;
    }

    /** An entity's own constructor is done. The constructors of its subclasses are still to run. */
    public static final class EntityConstructing extends EntityEvent {
        public EntityConstructing(Entity entity) {
            super(entity);
        }
    }
}
