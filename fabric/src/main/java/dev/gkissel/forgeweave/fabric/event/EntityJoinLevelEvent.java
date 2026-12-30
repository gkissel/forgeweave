package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/**
 * An entity is about to enter a level. Canceled, it stays out. Here only an entity that takes the place of a
 * plain dropped item is announced, before Fabric's own load events, so other mods see it finished.
 */
public final class EntityJoinLevelEvent extends EntityEvent implements ICancellableEvent {
    private final Level level;

    public EntityJoinLevelEvent(Entity entity, Level level) {
        super(entity);
        this.level = level;
    }

    public Level getLevel() {
        return level;
    }
}
