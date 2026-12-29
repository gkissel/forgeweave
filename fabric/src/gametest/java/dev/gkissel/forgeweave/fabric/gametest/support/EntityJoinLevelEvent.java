package dev.gkissel.forgeweave.fabric.gametest.support;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.fabric.event.Event;

/** An entity is about to be added to a level. Only the GameTests listen for it. */
public final class EntityJoinLevelEvent extends Event {
    private final Entity entity;
    private final Level level;

    public EntityJoinLevelEvent(Entity entity, Level level) {
        this.entity = entity;
        this.level = level;
    }

    public Entity getEntity() {
        return entity;
    }

    public Level getLevel() {
        return level;
    }
}
