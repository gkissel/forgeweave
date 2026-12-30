package dev.gkissel.forgeweave.client.throwing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.google.gson.JsonParser;

import dev.gkissel.forgeweave.client.throwing.ThrowAnimation.View;
import dev.gkissel.forgeweave.client.throwing.ThrowPlayback.Hand;
import dev.gkissel.forgeweave.client.throwing.ThrowPose.Bone;

/** The moves a hand goes through, told by the same facts the client has. Half a pixel is one frame's worth of motion. */
class ThrowPlaybackTest {

    private static final float FRAME = 1.0F / 60.0F;
    /** Pixels the hand may move in one frame. Its fastest throw covers about 5. */
    private static final float JUMP = 6.0F;

    private final ThrowPlayback playback = new ThrowPlayback();
    private View view = ThrowAnimationFilesTest.read("kunai").firstPerson();
    private float windUp = 0.75F;
    private double now;
    private double usedSince = Double.NaN;
    private boolean empty;
    private boolean held = true;
    private boolean vacant;
    private boolean remote;
    private Vector3f hand;

    /** Runs {@code seconds} of frames and fails if the hand jumps in any of them. */
    private void run(double seconds) {
        for (double end = now + seconds; now < end - 1.0E-6; now += FRAME) {
            boolean using = !Double.isNaN(usedSince);
            playback.update(view, new Hand(held, vacant, empty, using, using ? (float) (now - usedSince) : 0.0F,
                    using ? windUp : 0.0F, remote), now);
            if (playback.active(now)) {
                Vector3f next = new Vector3f(playback.pose(view, now).position(Bone.MAIN_ARM));
                if (hand != null) {
                    assertTrue(next.distance(hand) < JUMP, playback.move() + " jumps " + next.distance(hand) + " at " + now);
                }
                hand = next;
            } else {
                hand = null;
            }
        }
    }

    private void use() {
        usedSince = now;
    }

    /** The weapon is on its way back for {@code seconds}, which every tick tells. */
    private void comesBack(double seconds) {
        for (double end = now + seconds - 1.0E-6; now < end;) {
            playback.reach(view, now);
            run(0.05);
        }
    }

    private void letGo() {
        usedSince = Double.NaN;
    }

    private void weapon(String name, float windUp) {
        view = ThrowAnimationFilesTest.read(name).firstPerson();
        this.windUp = windUp;
    }

    @Test
    void drawsAndThenRests() {
        run(0.1);
        assertEquals(ThrowMove.DRAW, playback.move());
        run(1.0);
        assertEquals(ThrowMove.IDLE, playback.move());
    }

    @ParameterizedTest
    @ValueSource(floats = {0.45F, 0.5F, 0.65F, 0.75F, 1.25F, 1.5F, 2.0F}) // With and without 8 empty slots for Unladen.
    void windsUpInExactlyTheTimeTheThrowNeeds(float seconds) {
        windUp = seconds;
        run(1.0);
        use();
        run(seconds - 2 * FRAME);
        assertEquals(ThrowMove.AIM, playback.move());
        Vector3f last = view.clip(ThrowMove.AIM).at(Double.MAX_VALUE).position(Bone.MAIN_ARM);
        assertTrue(playback.pose(view, now).position(Bone.MAIN_ARM).distance(last) < 0.5F, "the clip fills the wind-up");
        run(3 * FRAME);
        assertEquals(ThrowMove.READY, playback.move());
    }

    @Test
    void throwsReloadsAndRests() {
        run(1.0);
        use();
        run(1.0);
        letGo();
        run(FRAME);
        assertEquals(ThrowMove.RELEASE, playback.move());
        assertTrue(playback.pose(view, now).weaponVisible());
        run(0.1);
        assertFalse(playback.pose(view, now).weaponVisible(), "it is in the air");
        run(0.4);
        assertEquals(ThrowMove.RELOAD, playback.move());
        run(0.6);
        assertEquals(ThrowMove.IDLE, playback.move());
        assertTrue(playback.pose(view, now).weaponVisible());
    }

    @Test
    void givingUpHalfwayGoesBackWithoutAThrow() {
        run(1.0);
        use();
        run(0.5);
        Vector3f raised = new Vector3f(playback.pose(view, now).position(Bone.MAIN_ARM));
        letGo();
        run(FRAME);
        assertEquals(ThrowMove.IDLE, playback.move());
        assertTrue(playback.pose(view, now).position(Bone.MAIN_ARM).distance(raised) < 0.5F, "it starts from where the hand was");
        run(0.5);
        assertTrue(playback.pose(view, now).weaponVisible());
    }

    @Test
    void aimsAgainInTheMiddleOfAThrow() {
        run(1.0);
        use();
        run(0.8);
        letGo();
        run(0.12);
        use();
        run(FRAME);
        assertEquals(ThrowMove.AIM, playback.move());
        run(0.8);
        assertEquals(ThrowMove.READY, playback.move());
    }

    @Test
    void theLastOneLeavesAnEmptyHandUntilOneIsPickedUp() {
        run(1.0);
        use();
        run(0.8);
        letGo();
        run(0.1);
        empty = true;
        run(0.6);
        assertEquals(ThrowMove.EMPTY, playback.move());
        assertFalse(playback.pose(view, now).weaponVisible());
        playback.refuse(view, now);
        assertEquals(ThrowMove.REFUSE, playback.move());
        run(0.6);
        assertEquals(ThrowMove.EMPTY, playback.move());
        empty = false;
        run(FRAME);
        assertEquals(ThrowMove.PICK_UP, playback.move());
        run(1.0);
        assertEquals(ThrowMove.IDLE, playback.move());
    }

    @Test
    void anotherItemEndsItAtOnce() {
        run(1.0);
        use();
        run(0.3);
        letGo();
        held = false;
        run(0.3);
        assertFalse(playback.active(now));
        held = true;
        run(FRAME);
        assertEquals(ThrowMove.DRAW, playback.move());
    }

    @Test
    void aBurstGoesBackAndForthAtTheShurikensPace() {
        weapon("shuriken", 0.0F);
        run(1.0);
        ThrowMove[] seen = new ThrowMove[4];
        for (int i = 0; i < seen.length; i++) {
            playback.thrown(view, now);
            seen[i] = playback.move();
            run(0.2 + FRAME); // The move is over by the time the next one flies.
        }
        assertEquals(List.of(ThrowMove.THROW, ThrowMove.THROW_BACK, ThrowMove.THROW, ThrowMove.THROW_BACK),
                List.of(seen));
        run(0.5);
        assertEquals(ThrowMove.IDLE, playback.move());
        playback.thrown(view, now);
        assertEquals(ThrowMove.THROW, playback.move(), "a new burst starts over");
    }

    @Test
    void theTridentsHandWaitsReachesAndCatches() {
        weapon("trident", 0.5F);
        run(1.0);
        use();
        run(0.6);
        letGo();
        run(0.1);
        held = false;
        vacant = true;
        run(0.2);
        assertEquals(ThrowMove.RELEASE, playback.move(), "the throw goes on with nothing in the hand");
        run(1.0);
        assertFalse(playback.active(now), "then the hand is vanilla's");
        assertTrue(playback.away());
        comesBack(0.2);
        assertEquals(ThrowMove.REACH, playback.move());
        held = true;
        vacant = false;
        run(FRAME);
        assertEquals(ThrowMove.CATCH, playback.move());
        run(1.0);
        assertEquals(ThrowMove.IDLE, playback.move());
    }

    @Test
    void aTridentIsDrawnAndNotCaughtOnceTheHandHeldSomethingElse() {
        weapon("trident", 0.5F);
        run(1.0);
        use();
        run(0.6);
        letGo();
        run(0.1);
        held = false;
        run(0.5);
        held = true;
        run(FRAME);
        assertEquals(ThrowMove.DRAW, playback.move());
    }

    /** Somebody else's trident is in the air before their hand is seen to let go, and is gone from it in the same tick. */
    @Test
    void someoneElsesTridentIsThrownAndCaught() {
        remote = true;
        weapon("trident", 0.5F);
        run(1.0);
        use();
        run(0.6);
        playback.released(view, now);
        run(0.05);
        assertEquals(ThrowMove.RELEASE, playback.move(), "the hand is still said to aim");
        letGo();
        held = false;
        vacant = true;
        run(0.2);
        assertEquals(ThrowMove.RELEASE, playback.move());
        run(1.0);
        comesBack(0.2);
        held = true;
        vacant = false;
        run(FRAME);
        assertEquals(ThrowMove.CATCH, playback.move());
        use();
        run(0.1);
        assertEquals(ThrowMove.AIM, playback.move(), "it can be aimed again");
    }

    @Test
    void someoneElsesThrowIsSeenThoughTheirHandEmptiedFirst() {
        remote = true;
        weapon("trident", 0.5F);
        run(1.0);
        use();
        run(0.6);
        letGo();
        held = false;
        vacant = true;
        run(0.05);
        playback.released(view, now);
        run(0.1);
        assertEquals(ThrowMove.RELEASE, playback.move());
        assertTrue(playback.away());
        assertEquals(1.0F, playback.weight(now), 1.0E-3F);
    }

    @Test
    void someoneElseWhoLowersAReadyWeaponHasNotThrownIt() {
        remote = true;
        run(1.0);
        use();
        run(0.8);
        assertEquals(ThrowMove.READY, playback.move());
        letGo();
        run(0.05);
        assertEquals(ThrowMove.IDLE, playback.move());
        playback.released(view, now);
        run(0.05);
        assertEquals(ThrowMove.RELEASE, playback.move(), "unless the projectile is seen after all");
    }

    /** A player who dies or changes dimension gets a new body, whose clock starts at 0. */
    @Test
    void aClockThatStartsOverDoesNotHideTheHand() {
        run(300.0);
        now = 0.0;
        hand = null;
        run(FRAME);
        assertEquals(ThrowMove.DRAW, playback.move());
        run(1.0);
        assertEquals(ThrowMove.IDLE, playback.move());
        assertEquals(1.0F, playback.weight(now));
        use();
        run(0.8);
        assertEquals(ThrowMove.READY, playback.move());
    }

    @Test
    void aReachForNothingEnds() {
        weapon("trident", 0.5F);
        run(1.0);
        use();
        run(0.6);
        letGo();
        run(0.1);
        held = false;
        vacant = true;
        run(1.0);
        comesBack(2.0);
        assertEquals(ThrowMove.REACH, playback.move(), "out for as long as it is coming");
        run(0.5);
        assertFalse(playback.active(now), "it went into another slot");
        assertFalse(playback.away(), "and the hand does not wait for the next one");
    }

    @Test
    void aRiptideThrowKeepsTheTridentInTheHand() {
        weapon("trident", 0.5F);
        run(1.0);
        use();
        run(0.6);
        letGo();
        run(0.05);
        playback.keep(view, now);
        run(0.3);
        assertEquals(ThrowMove.IDLE, playback.move());
        assertTrue(playback.pose(view, now).weaponVisible());
    }

    @Test
    void readsNumbersTheWayBlockbenchPlaysThem() {
        ThrowClip clip = ThrowClip.read(JsonParser.parseString("""
                {"length": 1, "tracks": {
                  "main_arm.position": [[0, 0, 0, 0], [0.5, 10, 0, 0], [1, 10, 4, 0]],
                  "weapon.position": [[0, 0, 0, 0, "linear"], [1, 8, 0, 0, "linear"]],
                  "torso.rotation": [[0, 0, 90, 0]],
                  "weapon.visible": [[0, 1], [0.4, 0]]}}""").getAsJsonObject());
        assertEquals(5.0F, clip.at(0.25).position(Bone.MAIN_ARM).x, 1.0E-4F);
        assertEquals(10.625F, clip.at(0.75).position(Bone.MAIN_ARM).x, 1.0E-4F, "a curve goes past a key it turns at");
        assertEquals(2.0F, clip.at(0.25).position(Bone.WEAPON).x, 1.0E-4F);
        assertTrue(clip.at(0.39).weaponVisible());
        assertFalse(clip.at(0.4).weaponVisible());
        Vector3f front = clip.at(0.7).rotation(Bone.TORSO).transform(new Vector3f(0.0F, 0.0F, 1.0F));
        assertEquals(1.0F, front.x, 1.0E-4F);
        assertEquals(10.0F, clip.at(9.0).position(Bone.MAIN_ARM).x, 1.0E-4F, "it stays at the end");
    }

    @Test
    void aModelPartTurnsTheWayTheQuaternionSays() {
        Random random = new Random(1499);
        for (int i = 0; i < 1000; i++) {
            Quaternionf rotation = new Quaternionf((float) random.nextGaussian(), (float) random.nextGaussian(),
                    (float) random.nextGaussian(), (float) random.nextGaussian()).normalize();
            Vector3f angles = ThirdPersonThrow.angles(rotation);
            float alike = Math.abs(new Quaternionf().rotationZYX(angles.z, angles.y, angles.x).dot(rotation));
            assertEquals(1.0F, alike, 1.0E-4F, rotation.toString());
        }
    }
}
