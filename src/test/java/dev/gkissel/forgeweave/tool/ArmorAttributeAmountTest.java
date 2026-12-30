package dev.gkissel.forgeweave.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.server.Bootstrap;

import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.ShippedMaterials;

/**
 * {@link ArmorStats#attributeAmount}: a worn set must add up to what its materials' decimals add up to.
 * Vanilla cuts the armor total down to a whole number, so a sum a hair under one costs a point of armor.
 */
class ArmorAttributeAmountTest {

    private static final BigDecimal QUARTER = new BigDecimal("0.25");
    private static List<Holder.Reference<Material>> all;
    private static List<Holder.Reference<Material>> platings;

    @BeforeAll
    static void loadShippedMaterials() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        all = ShippedMaterials.registries().lookupOrThrow(Material.REGISTRY).listElements().toList();
        platings = all.stream().filter(material -> material.value().plating().isPresent()).toList();
    }

    /** The decimal in the material's file, which is the shortest one that reads back as this float. */
    private static BigDecimal decimal(float value) {
        return new BigDecimal(Float.toString(value));
    }

    /** {@link ArmorStats#weigh} without rounding. */
    private static BigDecimal weigh(BigDecimal plating, BigDecimal other) {
        return other.compareTo(plating) >= 0 ? other : plating.subtract(plating.subtract(other).multiply(QUARTER));
    }

    private static BigDecimal exactHeavyArmor(ToolConstants.Entry entry, Material plating, Material plate) {
        BigDecimal own = decimal(ArmorStats.pieceOrNothing(entry, plating).armor());
        BigDecimal extra = weigh(own, decimal(ArmorStats.pieceOrNothing(entry, plate).armor()));
        return own.add(extra.multiply(new BigDecimal("0.4")));
    }

    /** Collects the sets whose total is wrong, and counts those plain floats would get wrong. */
    private static final class Sets {
        private final List<String> wrong = new ArrayList<>();
        private int checked;
        private int wrongAsFloats;

        void check(String what, float[] pieces, BigDecimal exact) {
            double forward = 0.0;
            double backward = 0.0;
            double floats = 0.0;
            for (int i = 0; i < pieces.length; i++) {
                forward += ArmorStats.attributeAmount(pieces[i]);
                backward += ArmorStats.attributeAmount(pieces[pieces.length - 1 - i]);
                floats += pieces[i];
            }
            int whole = exact.intValue();
            checked++;
            wrongAsFloats += Math.floor(floats) == whole ? 0 : 1;
            if (Math.floor(forward) != whole || forward != backward) {
                wrong.add(what + ": " + exact + " came out as " + forward + " and " + backward);
            }
        }

        void assertAllRight(int atLeast, int atLeastWrongAsFloats) {
            assertEquals(List.of(), wrong.stream().limit(10).toList());
            assertTrue(checked >= atLeast, "non-vacuity: only " + checked + " sets");
            assertTrue(wrongAsFloats >= atLeastWrongAsFloats, "non-vacuity: floats get only " + wrongAsFloats + " wrong");
        }
    }

    @Test
    void everyHeavySetGivesItsWholeArmor() {
        Sets oneMaterial = new Sets();
        Sets mixed = new Sets();
        for (Holder.Reference<Material> plating : platings) {
            for (Holder.Reference<Material> plate : all) {
                float[] pieces = new float[4];
                BigDecimal exact = BigDecimal.ZERO;
                for (int i = 0; i < 4; i++) {
                    ToolConstants.Entry entry = ToolConstants.HEAVY_ARMOR.get(i);
                    pieces[i] = ArmorStats.of(entry, List.of(plating.value(), plating.value(), plate.value()))
                            .orElseThrow().armor();
                    exact = exact.add(exactHeavyArmor(entry, plating.value(), plate.value()));
                }
                (plating == plate ? oneMaterial : mixed).check("heavy " + plating.getRegisteredName() + " with "
                        + plate.getRegisteredName() + " plates", pieces, exact);
            }
        }
        oneMaterial.assertAllRight(200, 100);
        mixed.assertAllRight(50_000, 10_000);
    }

    /** Light pieces have fractions too, so a set of two materials can miss: head and chest of one, legs and feet of the other. */
    @Test
    void everyLightSetOfOneOrTwoMaterialsGivesItsWholeArmor() {
        Sets sets = new Sets();
        for (Holder.Reference<Material> upper : platings) {
            for (Holder.Reference<Material> lower : platings) {
                float[] pieces = new float[4];
                BigDecimal exact = BigDecimal.ZERO;
                for (int i = 0; i < 4; i++) {
                    Material material = (i < 2 ? upper : lower).value();
                    pieces[i] = ArmorStats.of(ToolConstants.ARMOR.get(i), List.of(material, material)).orElseThrow().armor();
                    exact = exact.add(decimal(ArmorStats.pieceOrNothing(ToolConstants.ARMOR.get(i), material).armor()));
                }
                sets.check("light " + upper.getRegisteredName() + " over " + lower.getRegisteredName(), pieces, exact);
            }
        }
        sets.assertAllRight(50_000, 1);
    }

    /** Nothing cuts these two down, but knockback resistance stops all knockback at 1 and not at 0.9999999. */
    @Test
    void toughnessAndKnockbackResistanceAreNeverUnderTheirDecimal() {
        assertNeverUnder(Material.PlatingPiece::toughness, ArmorStats::toughness);
        assertNeverUnder(Material.PlatingPiece::knockbackResistance, ArmorStats::knockbackResistance);
    }

    private static void assertNeverUnder(Function<Material.PlatingPiece, Float> number, Function<ArmorStats, Float> built) {
        List<String> wrong = new ArrayList<>();
        List<Holder.Reference<Material>> mailles = all.stream().filter(material -> material.value().maille()).toList();
        for (Holder.Reference<Material> plating : platings) {
            for (Holder.Reference<Material> maille : mailles) {
                for (ToolConstants.Entry entry : ToolConstants.ARMOR) {
                    BigDecimal exact = weigh(decimal(number.apply(ArmorStats.pieceOrNothing(entry, plating.value()))),
                            decimal(number.apply(ArmorStats.pieceOrNothing(entry, maille.value()))));
                    double amount = ArmorStats.attributeAmount(built.apply(
                            ArmorStats.of(entry, List.of(plating.value(), maille.value())).orElseThrow()));
                    double over = new BigDecimal(amount).subtract(exact).doubleValue();
                    if (over < 0.0 || over > 1.0e-6) {
                        wrong.add(plating.getRegisteredName() + " with " + maille.getRegisteredName() + " maille, "
                                + entry.id() + ": " + exact + " came out as " + amount);
                    }
                }
            }
        }
        assertEquals(List.of(), wrong.stream().limit(10).toList());
    }

    @Test
    void aWholeNumberStaysAsItIsAndAFractionStaysTrue() {
        for (float whole = 0.0F; whole <= 30.0F; whole++) {
            assertEquals(whole, ArmorStats.attributeAmount(whole));
        }
        assertEquals(2.75, ArmorStats.attributeAmount(2.75F));
        assertEquals(8.4, ArmorStats.attributeAmount(6.0F * ToolConstants.HEAVY_ARMOR_FACTOR), 1.0e-6);
    }
}
