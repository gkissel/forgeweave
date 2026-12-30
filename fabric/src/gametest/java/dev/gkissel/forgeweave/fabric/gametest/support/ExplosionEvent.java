package dev.gkissel.forgeweave.fabric.gametest.support;

import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerExplosion;

import dev.gkissel.forgeweave.fabric.event.Event;

/** An explosion. Only the GameTests listen for it. */
public final class ExplosionEvent {
    /** It is about to go off. */
    public static final class Start extends Event {
        private final Level level;
        private final ServerExplosion explosion;

        public Start(Level level, ServerExplosion explosion) {
            this.level = level;
            this.explosion = explosion;
        }

        public Level getLevel() {
            return level;
        }

        public Explosion getExplosion() {
            return explosion;
        }
    }

    private ExplosionEvent() {}
}
