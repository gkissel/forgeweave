package dev.gkissel.forgeweave.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Issue #1261: a spear's attack stat picks vanilla's row for it, and stays sane past the last one. */
class SpearTierTest {

    /** Iron, diamond and netherite as vanilla 26.x ships them ({@code Item.Properties#spear}). */
    @Test
    void wholeStatsAreVanillasRows() {
        assertEquals(new SpearTier(0.65F, 0.7F, 15, 100, 14.0F, 200, 300), SpearTier.of(0.0F));
        assertEquals(new SpearTier(0.95F, 0.95F, 12, 50, 11.0F, 135, 225), SpearTier.of(2.0F));
        assertEquals(new SpearTier(1.05F, 1.075F, 10, 60, 10.0F, 130, 200), SpearTier.of(3.0F));
        assertEquals(new SpearTier(1.15F, 1.2F, 8, 50, 9.0F, 110, 175), SpearTier.of(4.0F));
    }

    @Test
    void statsBetweenTwoRowsAreBetweenThem() {
        SpearTier cobalt = SpearTier.of(2.1F);
        assertEquals(0.96F, cobalt.cooldown(), 1.0E-4F);
        assertEquals(0.9625F, cobalt.speedDamage(), 1.0E-4F);
    }

    /** Manyullyn's 6.72 and then something absurd: the stab stops slowing down, the charge keeps growing. */
    @Test
    void pastNetheriteOnlyTheChargeKeepsGrowing() {
        SpearTier manyullyn = SpearTier.of(6.72F);
        assertEquals(1.35F, manyullyn.cooldown(), 1.0E-4F);
        assertEquals(1.54F, manyullyn.speedDamage(), 1.0E-4F);
        assertEquals(8.0F, manyullyn.delay());
        SpearTier absurd = SpearTier.of(282.0F);
        assertEquals(1.35F, absurd.cooldown(), 1.0E-4F);
        assertTrue(absurd.speedDamage() > manyullyn.speedDamage());
    }

    @Test
    void aNegativeStatReadsAsWood() {
        assertEquals(SpearTier.of(0.0F), SpearTier.of(-3.0F));
    }
}
