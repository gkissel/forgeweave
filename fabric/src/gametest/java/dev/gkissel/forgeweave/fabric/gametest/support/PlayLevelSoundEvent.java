package dev.gkissel.forgeweave.fabric.gametest.support;

import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.fabric.event.Event;

/** A level plays a sound. Only the GameTests listen for it. */
public final class PlayLevelSoundEvent {
    /** It plays at a place. */
    public static final class AtPosition extends Event {
        private final Level level;
        private final Vec3 position;
        private final Holder<SoundEvent> sound;
        private final float volume;
        private final float pitch;

        public AtPosition(Level level, Vec3 position, Holder<SoundEvent> sound, float volume, float pitch) {
            this.level = level;
            this.position = position;
            this.sound = sound;
            this.volume = volume;
            this.pitch = pitch;
        }

        public Level getLevel() {
            return level;
        }

        public Vec3 getPosition() {
            return position;
        }

        public Holder<SoundEvent> getSound() {
            return sound;
        }

        public float getNewVolume() {
            return volume;
        }

        public float getNewPitch() {
            return pitch;
        }
    }

    private PlayLevelSoundEvent() {}
}
