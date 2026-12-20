package dev.gkissel.forgeweave.item;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Issue #1261: the shield's recovery time, vanilla's 5 seconds divided by the grip's durability modifier. */
class PlateShieldItemTest {

    @ParameterizedTest
    @CsvSource({
            "1.0, 100", // wood, and a vanilla shield
            "0.85, 118", // iron
            "1.4, 71", // the best handle in the roster
            "0.5, 150", // stone would be 10 seconds, capped
            "0.1, 150",
            "4.0, 50", // no material gets here; the floor is for a datapack's
    })
    void recoveryFollowsTheGripWithinItsLimits(float gripModifier, int ticks) {
        assertEquals(ticks, PlateShieldItem.recoveryTicks(gripModifier));
    }

    @Test
    void anAllWoodShieldRecoversLikeAVanillaOne() {
        assertEquals(PlateShieldItem.VANILLA_RECOVERY_TICKS, PlateShieldItem.recoveryTicks(1.0F));
    }
}
