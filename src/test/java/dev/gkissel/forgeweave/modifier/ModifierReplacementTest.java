package dev.gkissel.forgeweave.modifier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;

import dev.gkissel.forgeweave.api.modifier.Modifier;

/** The table in {@link ModifierReplacement} (issue #1498). What it does to a piece is {@code ElytraCreativeFlightGameTests}. */
class ModifierReplacementTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void eachFlightReplacesTheWeakerOnesAndNotTheOtherWayRound() {
        assertEquals(Set.of(ForgeweaveModifiers.ELYTRA_FLIGHT_ID, WornModifiers.DOUBLE_JUMP_ID, WornModifiers.SLOW_GLIDE_ID),
                ModifierReplacement.replacedBy(ForgeweaveModifiers.CREATIVE_FLIGHT_ID));
        assertEquals(Set.of(WornModifiers.DOUBLE_JUMP_ID, WornModifiers.SLOW_GLIDE_ID),
                ModifierReplacement.replacedBy(ForgeweaveModifiers.ELYTRA_FLIGHT_ID));
        assertFalse(ModifierReplacement.replaces(ForgeweaveModifiers.ELYTRA_FLIGHT_ID, ForgeweaveModifiers.CREATIVE_FLIGHT_ID));
    }

    /**
     * Taking a modifier off undoes its slots and nothing else, so nothing that hands out slots or
     * enchantments may be on the losing side of the table.
     */
    @Test
    void everyReplacedModifierIsOneThatCanSimplyBeTakenOff() {
        for (ResourceLocation id : ForgeweaveModifiers.ids()) {
            Set<ResourceLocation> weaker = ModifierReplacement.replacedBy(id);
            assertFalse(weaker.contains(id), id + " replaces itself");
            for (ResourceLocation gone : weaker) {
                Modifier modifier = ForgeweaveModifiers.get(gone);
                assertTrue(modifier != null, gone + " is not a modifier");
                assertEquals(0, modifier.bonusSlots(1), gone + " grants slots");
                assertTrue(modifier.grantedEnchantment(1).isEmpty(), gone + " grants an enchantment");
            }
        }
    }
}
