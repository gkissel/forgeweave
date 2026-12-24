package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.List;

import org.junit.jupiter.api.Test;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import dev.gkissel.forgeweave.block.EnergizedHeat;
import dev.gkissel.forgeweave.menu.EnergizedTankMenu.Status;

/** What the energized tank's screen says and draws, wherever that takes no running client. */
class EnergizedTankScreenTest {
    private static final EnergizedHeat.Source PAYS = new EnergizedHeat.Source(1300, 130, 72_000);
    private static final EnergizedHeat.Source DRY = new EnergizedHeat.Source(1300, 130, 30);
    private static final EnergizedHeat.Source UNSAMPLED = new EnergizedHeat.Source(0, 0, 72_000);

    @Test
    void theStatusLineGivesTheWorstNewsFirst() {
        // Each row fixes what the row above complained about and leaves everything after it wrong.
        assertEquals(Status.DISABLED, Status.of(false, UNSAMPLED, false, false, true, false));
        assertEquals(Status.NO_SAMPLE, Status.of(true, UNSAMPLED, true, false, true, false));
        assertEquals(Status.NO_ENERGY, Status.of(true, DRY, false, false, true, false));
        assertEquals(Status.NOT_FORMED, Status.of(true, PAYS, true, false, true, false));
        assertEquals(Status.OVERDRIVE, Status.of(true, PAYS, true, true, true, false));
        assertEquals(Status.OVERDRIVE, Status.of(true, PAYS, true, true, true, true));
        assertEquals(Status.IDLE, Status.of(true, PAYS, true, true, false, false));
        assertEquals(Status.HEATING, Status.of(true, PAYS, true, true, false, true));
    }

    @Test
    void aLitBarNeverSitsOverTheWordsNoEnergy() {
        EnergizedHeat.Source pricey = new EnergizedHeat.Source(1300, 40_000, 30_000);
        assertEquals(Status.LOW_ENERGY, Status.of(true, pricey, true, true, false, false));
    }

    @Test
    void cellsLightToTheNearestNinth() {
        assertEquals(6, EnergyCells.lit(72_000, 100_000, true));
        assertEquals(9, EnergyCells.lit(100_000, 100_000, true));
        assertEquals(9, EnergyCells.lit(Integer.MAX_VALUE, Integer.MAX_VALUE, true), "no overflow at the largest buffer");
        assertEquals(0, EnergyCells.lit(0, 100_000, false));
        assertEquals(0, EnergyCells.lit(30, 100_000, false), "what a dry tank has left over reads as empty");
        assertEquals(1, EnergyCells.lit(500, 100_000, true), "a tank that can still pay never looks empty");
        assertEquals(0, EnergyCells.lit(5, 0, false));
    }

    @Test
    void longNumbersAreShortenedRoundingDown() {
        assertEquals("999", EnergyCells.shortened(999));
        assertEquals("1.9k", EnergyCells.shortened(1_999));
        assertEquals("40.0k", EnergyCells.shortened(40_000));
        assertEquals("2.1G", EnergyCells.shortened(Integer.MAX_VALUE));
        assertEquals("2,147,483,647", EnergyCells.exact(Integer.MAX_VALUE));
    }

    @Test
    void theTimeLeftReadsInItsTwoLargestUnits() {
        assertDuration("minutes", 0, "00", 0);
        assertDuration("minutes", 1, "50", 110);
        assertDuration("hours", 1, "00", 3600);
        assertDuration("hours", 23, "59", 86_399);
        assertDuration("days", 4971, "00", 4971L * 86_400);
    }

    @Test
    void configMultipliersDropTheirTrailingZeros() {
        assertEquals("2", EnergizedTankScreen.factor(2.0D));
        assertEquals("2.5", EnergizedTankScreen.factor(2.5D));
        assertEquals("1.25", EnergizedTankScreen.factor(1.25D));
        assertEquals("100", EnergizedTankScreen.factor(100.0D));
    }

    /** A sprite id is a plain string, so a renamed file would only show up as a purple square in game. */
    @Test
    void everySpriteTheScreenAsksForIsThere() {
        for (String name : List.of("station/status_line", "station/energy_cells", "station/energy_cell_empty",
                "station/energy_cell", "station/energy_cell_overdrive", "station/gauge_marks",
                "energized_tank/switch_off", "energized_tank/switch_on", "energized_tank/knob",
                "energized_tank/knob_highlighted", "energized_tank/knob_disabled", "energized_tank/bolt_off",
                "energized_tank/bolt_on")) {
            String path = "/assets/forgeweave/textures/gui/sprites/" + name + ".png";
            assertNotNull(getClass().getResource(path), "missing sprite " + path);
        }
    }

    private static void assertDuration(String unit, long large, String small, long seconds) {
        Component text = EnergizedTankScreen.duration(seconds);
        TranslatableContents contents = (TranslatableContents) text.getContents();
        assertEquals("gui.forgeweave.energized_tank.duration." + unit, contents.getKey());
        assertEquals(List.of(large, small), List.of(contents.getArgs()));
    }
}
