package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** A long tool name stays inside the info panel. */
class InfoPanelCaptionTest {

    private static final int ROOM = InfoPanel.captionRoom(InfoPanel.WIDTH, 0);
    private static final int ROOM_BESIDE_HELP = InfoPanel.captionRoom(InfoPanel.WIDTH, 6);

    @Test
    void theRoomEndsInsideTheFrameAndBeforeTheHelpGlyph() {
        assertEquals(116, ROOM);
        assertEquals(102, ROOM_BESIDE_HELP);
    }

    @Test
    void aNameThatFitsKeepsItsSize() {
        assertEquals(1.0F, InfoPanel.captionScale(ROOM, ROOM));
    }

    @Test
    void aLongNameShrinksToExactlyTheRoom() {
        assertEquals(ROOM_BESIDE_HELP, 160 * InfoPanel.captionScale(160, ROOM_BESIDE_HELP), 0.01F);
    }

    @Test
    void aVeryLongNameStopsShrinkingAndIsCutInstead() {
        float scale = InfoPanel.captionScale(400, ROOM_BESIDE_HELP);
        assertEquals(0.6F, scale);
        assertEquals(ROOM_BESIDE_HELP, (int) (ROOM_BESIDE_HELP / scale) * scale, 0.6F);
    }
}
