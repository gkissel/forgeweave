package dev.gkissel.forgeweave.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;

/**
 * Issue #276: upstream 1.12's {@code oreToIngotRatio}, ported onto the melt-time ore bonus
 * Forgeweave already had (#99). Drives {@code SmelteryControllerBlockEntity#oreAmount} directly --
 * it takes the ratio as a parameter for exactly this reason, because the option lives in a
 * {@code SERVER}-type config spec that no unit test environment loads.
 *
 * <p>The other half of the coverage is the existing {@code SmelteryMeltingGameTests}: those melt
 * real ore in a real smeltery at the default ratio and pin the same numbers asserted here, so they
 * are what proves {@code finishMelting} actually routes through this method.
 */
class OreToIngotRatioTest {

    private static final float STANDARD = SmelteryCore.STANDARD.yieldMultiplier();
    private static final float NETHER = SmelteryCore.NETHER.yieldMultiplier();

    @Test
    void theDefaultRatioLeavesEveryShippedYieldExactlyWhereIssue99PutIt() {
        assertEquals(216, SmelteryControllerBlockEntity.oreAmount(
                MeltingRecipe.VALUE_INGOT, STANDARD, ForgeweaveConfig.ORE_TO_INGOT_BASELINE),
                "one iron ore under a Standard Core is still 1.5 ingots");
        assertEquals(288, SmelteryControllerBlockEntity.oreAmount(
                MeltingRecipe.VALUE_INGOT, NETHER, ForgeweaveConfig.ORE_TO_INGOT_BASELINE),
                "one iron ore under a Nether Core is still 2 ingots, upstream's own oreToIngotRatio");
    }

    @Test
    void loweringTheRatioLowersTheCoreTiersTogether() {
        // Ratio 1 is upstream's floor: one ore, one ingot -- under a Nether Core.
        assertEquals(MeltingRecipe.VALUE_INGOT,
                SmelteryControllerBlockEntity.oreAmount(MeltingRecipe.VALUE_INGOT, NETHER, 1.0D));
        assertEquals(108, SmelteryControllerBlockEntity.oreAmount(MeltingRecipe.VALUE_INGOT, STANDARD, 1.0D),
                "the Standard Core keeps its 3/4 of the Nether Core's share rather than being flattened");
    }

    /** The numbers in the option's own comment: the value is the Nether Core's, and the rest scale from it. */
    @Test
    void theRatioIsWhatANetherCoreGives() {
        double[] share = {0.75D, 1.0D, 1.25D, 1.5D};
        for (SmelteryCore core : SmelteryCore.values()) {
            for (double ratio : new double[] {1.0D, 2.0D, 4.0D}) {
                assertEquals(share[core.ordinal()] * ratio * MeltingRecipe.VALUE_INGOT, SmelteryControllerBlockEntity.oreAmount(
                        MeltingRecipe.VALUE_INGOT, core.yieldMultiplier(), ratio), 1.0e-9, core.id() + " at " + ratio);
            }
        }
    }

    @Test
    void raisingTheRatioRaisesYieldProportionally() {
        assertEquals(4 * MeltingRecipe.VALUE_INGOT,
                SmelteryControllerBlockEntity.oreAmount(MeltingRecipe.VALUE_INGOT, NETHER, 4.0D));
    }

    @Test
    void aFractionalResultFloorsRatherThanRounds() {
        // 144 x 1.5 x (1.1 / 2) = 118.8 -- the ordinary int cast this replaced, kept deliberately.
        assertEquals(118, SmelteryControllerBlockEntity.oreAmount(MeltingRecipe.VALUE_INGOT, STANDARD, 1.1D));
    }

    /** Maintainer decision on #1250's follow-up: one, 1.33, 1.67 and two ingots from Standard up to Deep. */
    @Test
    void aProcessedOreYieldsTheOreScaleDividedByTheStandardCores() {
        int[] expected = {144, 192, 240, 288};
        for (SmelteryCore core : SmelteryCore.values()) {
            assertEquals(expected[core.ordinal()], SmelteryControllerBlockEntity.processedOreAmount(
                    MeltingRecipe.VALUE_INGOT, core.yieldMultiplier(), ForgeweaveConfig.ORE_TO_INGOT_BASELINE), core.id());
        }
    }

    @Test
    void theRatioScalesOresAndProcessedOresAlike() {
        for (SmelteryCore core : SmelteryCore.values()) {
            for (double ratio : new double[] {1.0D, 3.0D, 4.0D}) {
                int ore = SmelteryControllerBlockEntity.oreAmount(MeltingRecipe.VALUE_INGOT, core.yieldMultiplier(), ratio);
                int processed = SmelteryControllerBlockEntity.processedOreAmount(
                        MeltingRecipe.VALUE_INGOT, core.yieldMultiplier(), ratio);
                assertEquals(ore / 1.5D, processed, 1.0e-9, core.id() + " at " + ratio);
            }
        }
    }

    /** Fractions floor, but no core gives less than the tier below it, and a Standard Core gives the exact amount. */
    @Test
    void roundingNeverPutsABetterCoreBehindAWorseOne() {
        for (int amount = 1; amount <= 2 * MeltingRecipe.VALUE_BLOCK; amount++) {
            int previous = amount;
            for (SmelteryCore core : SmelteryCore.values()) {
                int yield = SmelteryControllerBlockEntity.processedOreAmount(amount, core.yieldMultiplier(),
                        ForgeweaveConfig.ORE_TO_INGOT_BASELINE);
                if (core == SmelteryCore.STANDARD) {
                    assertEquals(amount, yield);
                }
                assertTrue(yield >= previous, amount + " mB in a " + core.id() + " gives " + yield);
                previous = yield;
            }
        }
    }
}
