package dev.gkissel.forgeweave.client.throwing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.google.gson.JsonParser;

import dev.gkissel.forgeweave.client.throwing.ThrowAnimation.View;
import dev.gkissel.forgeweave.client.throwing.ThrowPose.Bone;

/** The animation files that ship with the mod. */
class ThrowAnimationFilesTest {

    /** Half of what the game shows beside and above the crosshair, one block ahead, at its fixed 70 degrees for the hand. */
    private static final float UP = (float) Math.tan(Math.toRadians(35.0));
    private static final float SIDE = UP * 16.0F / 9.0F;

    private static Path folder() {
        try {
            return Path.of(ThrowAnimation.class.getResource("/assets/forgeweave/" + ThrowAnimations.FOLDER).toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    static ThrowAnimation read(String weapon) {
        try (Reader reader = Files.newBufferedReader(folder().resolve(weapon + ".json"))) {
            return ThrowAnimation.read(JsonParser.parseReader(reader).getAsJsonObject());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void everyFileIsAWeaponsAndReads() throws IOException {
        try (Stream<Path> files = Files.list(folder())) {
            assertEquals(List.of("francisca.json", "kunai.json", "shuriken.json", "trident.json"),
                    files.map(file -> file.getFileName().toString()).sorted().toList());
        }
        assertTrue(read("shuriken").firstPerson().has(ThrowMove.THROW_BACK));
        assertTrue(read("trident").firstPerson().has(ThrowMove.CATCH) && read("trident").firstPerson().has(ThrowMove.REACH));
    }

    /** Without this file Epic Fight draws the hand itself in battle mode, and the animation is never seen there. */
    @ParameterizedTest
    @ValueSource(strings = {"francisca", "kunai", "shuriken", "trident"})
    void epicFightLeavesTheHandToUs(String weapon) throws IOException {
        Path file = folder().resolveSibling("item_skins").resolve(weapon + ".json");
        try (Reader reader = Files.newBufferedReader(file)) {
            assertTrue(JsonParser.parseReader(reader).getAsJsonObject().get("force_vanilla_first_person").getAsBoolean());
        }
    }

    /** In first person the arm is one block 12 pixels long, and the end with the shoulder must not come into view. */
    @ParameterizedTest
    @ValueSource(strings = {"francisca", "kunai", "shuriken", "trident"})
    void theArmNeverShowsWhereItWasCutOff(String weapon) {
        read(weapon).firstPerson().moves().forEach((move, clip) -> {
            for (double time = 0.0; time <= clip.length(); time += 1.0 / 60.0) {
                ThrowPose pose = clip.at(time);
                assertTrue(hidden(pose, Bone.MAIN_ARM), weapon + " " + move + " at " + time);
                assertTrue(!clip.offArm() || hidden(pose, Bone.OFF_ARM), weapon + " " + move + ", other arm, at " + time);
            }
        });
    }

    private static boolean hidden(ThrowPose pose, Bone arm) {
        boolean behind = true;
        boolean below = true;
        boolean above = true;
        boolean right = true;
        boolean left = true;
        for (int corner = 0; corner < 4; corner++) {
            Vector3f at = pose.rotation(arm).transform(new Vector3f(corner % 2 == 0 ? -2.25F : 2.25F, 12.25F, corner < 2 ? -2.25F : 2.25F))
                    .add(pose.position(arm));
            behind &= at.z > -0.8F;
            below &= at.y < UP * at.z;
            above &= at.y > -UP * at.z;
            right &= at.x > -SIDE * at.z;
            left &= at.x < SIDE * at.z;
        }
        return behind || below || above || right || left;
    }

    /** What a hand does next starts where the move before it ended, so that only a change of plans needs blending. */
    @ParameterizedTest
    @ValueSource(strings = {"francisca", "kunai", "shuriken", "trident"})
    void movesJoin(String weapon) {
        ThrowAnimation animation = read(weapon);
        for (View view : List.of(animation.firstPerson(), animation.thirdPerson())) {
            joins(weapon, view, ThrowMove.DRAW, ThrowMove.IDLE);
            joins(weapon, view, ThrowMove.PICK_UP, ThrowMove.IDLE);
            joins(weapon, view, ThrowMove.RELOAD, ThrowMove.IDLE);
            joins(weapon, view, ThrowMove.IDLE, ThrowMove.AIM);
            joins(weapon, view, ThrowMove.AIM, ThrowMove.READY);
            joins(weapon, view, ThrowMove.REACH, ThrowMove.CATCH);
            joins(weapon, view, ThrowMove.CATCH, ThrowMove.IDLE);
            joins(weapon, view, ThrowMove.IDLE, ThrowMove.JAB);
            joins(weapon, view, ThrowMove.JAB, ThrowMove.IDLE);
            joins(weapon, view, ThrowMove.IDLE, ThrowMove.THROW);
            joins(weapon, view, ThrowMove.THROW, ThrowMove.THROW_BACK);
            joins(weapon, view, ThrowMove.THROW_BACK, ThrowMove.IDLE);
            joins(weapon, view, ThrowMove.REFUSE, ThrowMove.EMPTY);
            for (ThrowMove loop : new ThrowMove[] {ThrowMove.IDLE, ThrowMove.READY, ThrowMove.EMPTY}) {
                joins(weapon, view, loop, loop);
            }
        }
    }

    private static void joins(String weapon, View view, ThrowMove first, ThrowMove second) {
        if (!view.has(first) || !view.has(second)) {
            return;
        }
        ThrowPose end = view.clip(first).at(view.clip(first).length() - 1.0E-4);
        ThrowPose start = view.clip(second).at(0.0);
        assertTrue(end.position(Bone.MAIN_ARM).distance(start.position(Bone.MAIN_ARM)) < 0.1F, weapon + ": " + first + " to " + second);
        float alike = Math.abs(end.rotation(Bone.MAIN_ARM).dot(start.rotation(Bone.MAIN_ARM)));
        assertTrue(alike > 0.999F, weapon + ": the arm turns between " + first + " and " + second + ", " + alike);
    }
}
