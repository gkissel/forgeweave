package dev.gkissel.forgeweave.caster;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SideModeTest {
    @Test
    void twoFacesTogetherAllowWhatEitherDoes() {
        assertEquals(SideMode.IN_AND_OUT, SideMode.INPUT.with(SideMode.OUTPUT));
        assertEquals(SideMode.INPUT, SideMode.INPUT.with(SideMode.OFF));
        assertEquals(SideMode.OFF, SideMode.OFF.with(SideMode.OFF));
        for (SideMode mode : SideMode.values()) {
            assertEquals(mode, SideMode.of(mode.accepts(), mode.gives()));
        }
    }
}
