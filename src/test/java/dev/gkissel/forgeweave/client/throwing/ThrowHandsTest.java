package dev.gkissel.forgeweave.client.throwing;

import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.gkissel.forgeweave.client.throwing.ThrowAnimation.View;

/** Which hand a projectile came from, and which throws of this client's own it has shown already. */
class ThrowHandsTest {

    private static final ThrowAnimation SHURIKEN = ThrowAnimationFilesTest.read("shuriken");

    @ParameterizedTest
    @ValueSource(strings = {"kunai", "francisca", "trident"})
    void onlyTheHandWithThatWeaponThrows(String other) {
        ThrowAnimation weapon = ThrowAnimationFilesTest.read(other);
        assertEquals(OFF_HAND, ThrowHands.thrower(weapon, SHURIKEN, weapon, MAIN_HAND, OFF_HAND));
        assertEquals(MAIN_HAND, ThrowHands.thrower(SHURIKEN, SHURIKEN, weapon, MAIN_HAND, OFF_HAND));
        assertEquals(OFF_HAND, ThrowHands.thrower(SHURIKEN, weapon, SHURIKEN, MAIN_HAND, MAIN_HAND),
                "a swing with the other hand does not make it the thrower");
        assertNull(ThrowHands.thrower(weapon, SHURIKEN, null, MAIN_HAND, MAIN_HAND));
    }

    @Test
    void theBusyHandThrowsWhenBothHaveTheWeapon() {
        ThrowAnimation kunai = ThrowAnimationFilesTest.read("kunai");
        assertEquals(OFF_HAND, ThrowHands.thrower(kunai, kunai, kunai, MAIN_HAND, OFF_HAND));
        assertEquals(OFF_HAND, ThrowHands.thrower(SHURIKEN, SHURIKEN, SHURIKEN, OFF_HAND, MAIN_HAND));
        assertEquals(MAIN_HAND, ThrowHands.thrower(SHURIKEN, SHURIKEN, SHURIKEN, null, OFF_HAND));
    }

    @Test
    void aProjectileShowsOnlyAThrowThatHasNotBeenShown() {
        ThrowHands.Side side = new ThrowHands.Side();
        side.animation = SHURIKEN;
        View view = side.view(true);
        side.playback.update(view, new ThrowPlayback.Hand(true, false, false, false, 0.0F, 0.0F, false), 0.0);
        side.throwNow(view, 1.0);
        assertEquals(ThrowMove.THROW, side.playback.move());
        side.thrownByServer(view, 1.1);
        assertEquals(ThrowMove.THROW, side.playback.move(), "the answer to the throw above");
        side.thrownByServer(view, 1.2);
        assertEquals(ThrowMove.THROW_BACK, side.playback.move(), "one the client did not expect");
    }

    @Test
    void aThrowTheServerRefusedDoesNotSwallowALaterOne() {
        ThrowHands.Side side = new ThrowHands.Side();
        side.animation = SHURIKEN;
        View view = side.view(true);
        side.playback.update(view, new ThrowPlayback.Hand(true, false, false, false, 0.0F, 0.0F, false), 0.0);
        side.throwNow(view, 1.0);
        double later = 1.0 + ThrowHands.ANSWER / 2.0;
        side.throwNow(view, later);
        side.thrownByServer(view, 1.05 + ThrowHands.ANSWER);
        assertEquals(ThrowMove.THROW_BACK, side.playback.move(), "answers the second one");
        side.thrownByServer(view, 1.1 + ThrowHands.ANSWER);
        assertEquals(ThrowMove.THROW, side.playback.move());
    }
}
