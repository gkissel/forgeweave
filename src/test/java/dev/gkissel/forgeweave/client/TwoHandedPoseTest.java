package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.joml.Vector3f;
import org.joml.Quaternionf;
import org.junit.jupiter.api.Test;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;

/** The two-handed grip: the second hand has to be on the sword, for either main hand. */
class TwoHandedPoseTest {

    /** The broadsword's pommel in the holding arm's own pixels, through {@code item/handheld}'s display. */
    private static final Vector3f POMMEL = new Vector3f(-1.0F, 8.04F, 2.29F);
    /** The middle of the other arm's hand, in that arm's pixels. */
    private static final Vector3f HAND = new Vector3f(1.0F, 9.0F, -0.5F);
    /** Half a hand is 2 pixels. */
    private static final float HAND_REACH = 2.0F;

    private static ModelPart arm() {
        return new ModelPart(List.of(), Map.of());
    }

    private static Vector3f place(ModelPart arm, Vector3f point) {
        return new Vector3f(point)
                .rotate(new Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot));
    }

    @Test
    void theOtherHandReachesThePommel() {
        for (boolean using : new boolean[] {false, true}) {
            ModelPart right = arm();
            ModelPart left = arm();
            TwoHandedPose.animate(right, left, HumanoidArm.RIGHT, using, 0.0F);
            Vector3f pommel = place(right, POMMEL).add(-5.0F, 2.0F, 0.0F);
            Vector3f hand = place(left, HAND).add(5.0F, 2.0F, 0.0F);
            assertTrue(pommel.distance(hand) < HAND_REACH,
                    "using=" + using + ": the hand is " + pommel.distance(hand) + " pixels off the pommel");
        }
    }

    @Test
    void aLeftHandedHolderIsTheMirrorImage() {
        for (boolean using : new boolean[] {false, true}) {
            ModelPart right = arm();
            ModelPart left = arm();
            TwoHandedPose.animate(right, left, HumanoidArm.RIGHT, using, -0.3F);
            ModelPart mirroredRight = arm();
            ModelPart mirroredLeft = arm();
            TwoHandedPose.animate(mirroredRight, mirroredLeft, HumanoidArm.LEFT, using, -0.3F);
            assertMirrored(right, mirroredLeft);
            assertMirrored(left, mirroredRight);
        }
    }

    private static void assertMirrored(ModelPart part, ModelPart mirror) {
        assertEquals(part.xRot, mirror.xRot, 1.0E-5F);
        assertEquals(part.yRot, -mirror.yRot, 1.0E-5F);
        assertEquals(part.zRot, -mirror.zRot, 1.0E-5F);
    }
}
