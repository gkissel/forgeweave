package dev.gkissel.forgeweave.fabric.world;

import java.util.function.BooleanSupplier;

/** Added to {@code TooltipFlag}. */
public interface TooltipFlagExtension {
    /** Whether shift is held. A server has no keyboard, so there it never is. */
    default boolean hasShiftDown() {
        return Keyboard.shift.getAsBoolean();
    }

    /** Where the client says how to find out. */
    final class Keyboard {
        private static volatile BooleanSupplier shift = () -> false;

        public static void shiftIs(BooleanSupplier held) {
            shift = held;
        }

        private Keyboard() {}
    }
}
