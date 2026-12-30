package dev.gkissel.forgeweave.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.world.item.ItemDisplayContext;

/**
 * Issue #1326: either hand holds the trident where the game holds its own. The numbers are the rotation and
 * the translation that its trident models give for each hand, which it mirrors for the left one itself.
 */
class TridentHeldModelTest {

    @ParameterizedTest
    @CsvSource({
            "FIRST_PERSON_RIGHT_HAND, false, 0, -90, 25, -3, 17, 1", "FIRST_PERSON_LEFT_HAND, false, 0, 90, -25, 13, 17, 1",
            "THIRD_PERSON_RIGHT_HAND, false, 0, 60, 0, 11, 17, -2", "THIRD_PERSON_LEFT_HAND, false, 0, 60, 0, 3, 17, 12",
            "FIRST_PERSON_RIGHT_HAND, true, 0, -90, 25, -3, 17, 1", "FIRST_PERSON_LEFT_HAND, true, 0, 90, -25, 13, 17, 1",
            "THIRD_PERSON_RIGHT_HAND, true, 0, 90, 180, 8, -17, 9", "THIRD_PERSON_LEFT_HAND, true, 0, 90, 180, 8, -17, -7"})
    void itIsHeldWhereVanillasIs(ItemDisplayContext context, boolean throwing, float pitch, float yaw, float roll,
            float x, float y, float z) {
        ItemTransform ours = TridentHeldModel.placing(context, throwing);
        assertClose(new Vector3f(pitch, yaw, roll), ours.rotation());
        assertClose(new Vector3f(x, y, z).div(16.0F), ours.translation());
    }

    private static void assertClose(Vector3f vanilla, Vector3fc ours) {
        assertEquals(0.0F, vanilla.distance(ours), 1.0E-4F, "vanilla " + vanilla + ", ours " + ours);
    }
}
