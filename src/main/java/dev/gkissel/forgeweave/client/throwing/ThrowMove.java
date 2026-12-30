package dev.gkissel.forgeweave.client.throwing;

import java.util.Locale;

/** One thing a hand does with a weapon that is thrown. The names in lower case are the ones in the animation files. */
public enum ThrowMove {
    DRAW,
    IDLE,
    /** Winding up. Played over exactly the time the throw needs, whatever its length in the file. */
    AIM,
    /** Wound up and still held. */
    READY,
    RELEASE,
    /** The next one of many comes to the hand. */
    RELOAD,
    /** None left. */
    EMPTY,
    /** Right click with none left. */
    REFUSE,
    PICK_UP,
    /** The hand goes out for a weapon that flies back to it. */
    REACH,
    CATCH,
    JAB,
    /** A throw without a wind-up. */
    THROW,
    /** The throw that starts where {@link #THROW} ends. */
    THROW_BACK;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    boolean aiming() {
        return this == AIM || this == READY;
    }

    boolean throwing() {
        return this == THROW || this == THROW_BACK;
    }
}
