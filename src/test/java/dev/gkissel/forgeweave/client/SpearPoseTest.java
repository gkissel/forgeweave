package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.gkissel.forgeweave.tool.SpearTier;

/** Issue #1261: the spear is level when it can hit, and back at rest when the attack is over. */
class SpearPoseTest {

    private static final SpearTier IRON = SpearTier.of(2.0F);

    @Test
    void aStabDrawsBackDrivesOutAndComesToRest() {
        assertSame(SpearPose.REST, SpearPose.stab(0.0F));
        assertTrue(SpearPose.stab(0.06F).thrust() < 0.0F, "drawn back first");
        assertEquals(1.0F, SpearPose.stab(0.3F).level(), 1.0E-4F);
        assertEquals(1.0F, SpearPose.stab(0.3F).thrust(), 1.0E-4F);
        assertSame(SpearPose.REST, SpearPose.stab(1.0F));
    }

    @Test
    void aChargeIsLevelOnceItCanHitAndGoesBackUpWhenSpent() {
        assertEquals(0.0F, SpearPose.charge(IRON, 0.0F).level(), 1.0E-4F);
        assertEquals(1.0F, SpearPose.charge(IRON, IRON.delay()).level(), 1.0E-4F);
        assertEquals(0.0F, SpearPose.charge(IRON, IRON.delay()).droop(), 1.0E-4F);
        assertEquals(1.0F, SpearPose.charge(IRON, IRON.delay() + IRON.knockbackTicks()).droop(), 1.0E-4F);
        SpearPose spent = SpearPose.charge(IRON, IRON.delay() + IRON.damageTicks());
        assertEquals(0.0F, spent.level(), 1.0E-4F);
        assertEquals(0.0F, spent.thrust(), 1.0E-4F);
        assertEquals(0.0F, spent.droop(), 1.0E-4F);
    }
}
