package dev.gkissel.forgeweave.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The curve itself; {@code gametest.ArmorOverflowGameTests} runs it through real blows. */
class ArmorOverflowTest {

    private static final float CEILING = 0.92F;
    private static final float[] BLOWS = {1.0F, 5.0F, 10.0F, 20.0F, 40.0F, 100.0F, 1000.0F};

    /** Vanilla's answer at 30 armor and 20 toughness. */
    private static float vanilla(float blow) {
        return blow * (1.0F - Math.clamp(30.0F - blow / 7.0F, 6.0F, 20.0F) / 25.0F);
    }

    private static float taken(float armor, float toughness, float blow) {
        return new ArmorOverflow(armor, toughness).taken(blow, vanilla(blow), 30.0F, 20.0F, CEILING);
    }

    @Test
    void thereIsNoJumpAtTheLimit() {
        for (float blow : BLOWS) {
            assertEquals(vanilla(blow), taken(0.0F, 0.0F, blow), "no overflow must be vanilla at " + blow);
            assertEquals(vanilla(blow), taken(0.01F, 0.0F, blow), blow * 1.0e-3F, "a hair past the limit at " + blow);
        }
    }

    @Test
    void everyPointHelpsLessThanTheLastAndTheCeilingHolds() {
        for (float blow : BLOWS) {
            float before = vanilla(blow);
            float lastGain = Float.MAX_VALUE;
            for (int armor = 5; armor <= 100; armor += 5) {
                float now = taken(armor, 0.0F, blow);
                assertTrue(now < before, armor + " extra armor must help against " + blow);
                assertTrue(before - now <= lastGain + 1.0e-3F * blow, "diminishing returns at " + armor + " against " + blow);
                assertTrue(now > blow * (1.0F - CEILING), "the ceiling must hold at " + armor + " against " + blow);
                lastGain = before - now;
                before = now;
            }
        }
    }

    /** Toughness past 20 is only worth something against a blow big enough to wear armor down. */
    @Test
    void toughnessAlonePaysOffAgainstBigBlows() {
        assertTrue(taken(0.0F, 20.0F, 100.0F) < 0.9F * vanilla(100.0F));
        assertEquals(1.0F, taken(0.0F, 20.0F, 5.0F) / vanilla(5.0F), 0.05F);
    }
}
