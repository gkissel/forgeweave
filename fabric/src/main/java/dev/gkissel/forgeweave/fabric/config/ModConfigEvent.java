package dev.gkissel.forgeweave.fabric.config;

import dev.gkissel.forgeweave.fabric.event.Event;

/** The values of a config file changed. */
public abstract class ModConfigEvent extends Event {
    private final ModConfig config;

    ModConfigEvent(ModConfig config) {
        this.config = config;
    }

    public ModConfig getConfig() {
        return config;
    }

    /** The file was read for the first time, or a server sent its own. */
    public static final class Loading extends ModConfigEvent {
        Loading(ModConfig config) {
            super(config);
        }
    }

    /** The file changed while the game ran. */
    public static final class Reloading extends ModConfigEvent {
        Reloading(ModConfig config) {
            super(config);
        }
    }

    /** The world the values belonged to is gone. */
    public static final class Unloading extends ModConfigEvent {
        Unloading(ModConfig config) {
            super(config);
        }
    }
}
