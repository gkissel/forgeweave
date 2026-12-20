package dev.gkissel.forgeweave.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import com.mojang.blaze3d.vertex.PoseStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.client.model.effects.SpearAnimations;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.KineticWeapon;

/**
 * Holds {@link SpearHeldModel#counterRoll} to vanilla's own charge animation: if a version changes when or
 * around what vanilla rolls the spear, this fails.
 */
class SpearHeldModelTest {
    private static final KineticWeapon CHARGE = new KineticWeapon(10, 12,
            KineticWeapon.Condition.ofAttackerSpeed(50, 8.0F), KineticWeapon.Condition.ofAttackerSpeed(100, 5.0F),
            KineticWeapon.Condition.ofRelativeSpeed(150, 4.6F), 0.38F, 1.0F, Optional.empty(), Optional.empty());
    private static final float STEP = 0.25F;
    private static final int CHARGE_TICKS = 170;
    /** The degrees vanilla's tired first-person wobble turns the blade by, which stays. */
    private static final double WOBBLE = 4.1;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void vanillaRollsTheSpearFlat() {
        assertEquals(90.0, roll(vanilla(30.0F, false, false)), 0.01);
        assertEquals(90.0, roll(vanilla(30.0F, true, false)), 0.01);
    }

    @Test
    void bladeStaysUprightThroughTheWholeChargeInBothViewsAndHands() {
        for (boolean firstPerson : new boolean[] {false, true}) {
            for (boolean left : new boolean[] {false, true}) {
                for (float ticks = STEP; ticks < CHARGE_TICKS; ticks += STEP) {
                    Matrix4f held = vanilla(ticks, firstPerson, left)
                            .mul(SpearHeldModel.counterRoll(CHARGE, ticks, firstPerson, left));
                    double roll = roll(held);
                    assertTrue(roll < (firstPerson ? WOBBLE : 0.1),
                            roll + " degrees at " + ticks + ", first person " + firstPerson + ", left " + left);
                }
            }
        }
    }

    @Test
    void nothingTurnsBeforeTheChargeOrOnceTired() {
        for (boolean firstPerson : new boolean[] {false, true}) {
            assertTrue(new Matrix4f().equals(SpearHeldModel.counterRoll(CHARGE, 0.0F, firstPerson, false), 1.0E-6F));
            assertTrue(new Matrix4f().equals(SpearHeldModel.counterRoll(CHARGE, 100.0F, firstPerson, false), 1.0E-6F));
        }
    }

    /** Vanilla's charge animation {@code ticks} in, as the view calls it. */
    private static Matrix4f vanilla(float ticks, boolean firstPerson, boolean left) {
        ItemStack spear = new ItemStack(Items.IRON_SPEAR);
        spear.set(DataComponents.KINETIC_WEAPON, CHARGE);
        PoseStack pose = new PoseStack();
        HumanoidArm arm = left ? HumanoidArm.LEFT : HumanoidArm.RIGHT;
        if (firstPerson) {
            SpearAnimations.firstPersonUse(0.0F, pose, ticks - 1.0F, arm, spear);
        } else {
            SpearAnimations.thirdPersonUseItem(new ArmedEntityRenderState(), pose, ticks, arm, spear);
        }
        return new Matrix4f(pose.last().pose());
    }

    /** Degrees between the hand's X axis, the one a flat blade tips toward, and where {@code pose} puts it. */
    private static double roll(Matrix4f pose) {
        return Math.toDegrees(pose.transformDirection(new Vector3f(1.0F, 0.0F, 0.0F)).angle(new Vector3f(1.0F, 0.0F, 0.0F)));
    }
}
