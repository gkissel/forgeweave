package dev.gkissel.forgeweave.movement;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Issue #1326: Depth Strider waits for the whole dash on the client too, which hears of the spin late. */
class TridentDashSpinTest {

    @Test
    void theClientTakesTheSpinForGrantedUntilTheServerSaysSo() {
        TridentDash.Spin spin = new TridentDash.Spin(100, false);
        assertTrue(spin.isOn(100, false), "in the tick of the dash");
        assertTrue(spin.isOn(103, false), "while the server's answer is on its way");
        assertTrue(spin.isOn(104, true), "once it is here");
        assertFalse(spin.isOn(110, false), "and no longer once the server ends it");
        assertFalse(spin.isOn(111, false), "for good");
    }

    @Test
    void aSpinTheServerNeverConfirmsRunsOut() {
        TridentDash.Spin spin = new TridentDash.Spin(100, false);
        assertTrue(spin.isOn(120, false));
        assertFalse(spin.isOn(121, false));
    }

    /** Let go again before the server's word that the first dash is over has arrived. */
    @Test
    void theEndOfTheLastDashDoesNotEndThisOne() {
        TridentDash.Spin spin = new TridentDash.Spin(100, true);
        assertTrue(spin.isOn(100, true), "the last dash still seems to be on");
        assertTrue(spin.isOn(102, false), "and its end arrives");
        assertTrue(spin.isOn(104, true), "then this one's start");
        assertFalse(spin.isOn(112, false), "and this one's end");
    }

    @Test
    void aDashThatRunsIntoTheNextStillRunsOut() {
        TridentDash.Spin spin = new TridentDash.Spin(100, true);
        assertTrue(spin.isOn(120, true));
        assertFalse(spin.isOn(121, true));
    }
}
