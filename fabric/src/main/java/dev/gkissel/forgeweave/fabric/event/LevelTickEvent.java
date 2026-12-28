package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.level.Level;

/** A server level's tick. */
public abstract class LevelTickEvent extends Event {
    private final Level level;

    protected LevelTickEvent(Level level) {
        this.level = level;
    }

    public Level getLevel() {
        return level;
    }

    public static final class Post extends LevelTickEvent {
        public Post(Level level) {
            super(level);
        }
    }
}
