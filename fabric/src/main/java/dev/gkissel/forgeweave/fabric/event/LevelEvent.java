package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.world.level.Level;

/** Something about a whole level, on either side. */
public abstract class LevelEvent extends Event {
    private final Level level;

    protected LevelEvent(Level level) {
        this.level = level;
    }

    public Level getLevel() {
        return level;
    }

    /** The level goes away. The client posts it when it leaves one, for another or for good. */
    public static final class Unload extends LevelEvent {
        public Unload(Level level) {
            super(level);
        }
    }
}
