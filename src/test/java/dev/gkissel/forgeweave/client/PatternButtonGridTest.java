package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import dev.gkissel.forgeweave.menu.StencilTableMenu;

/**
 * The glaive blade was the 37th pattern, and its button fell off the bottom of a 240px window. Every
 * button has to be on screen at 320x240, the smallest size vanilla scales a window to, with room for
 * a few patterns that don't exist yet.
 */
class PatternButtonGridTest {
    private static final int PANEL_WIDTH = 176;
    private static final int PANEL_HEIGHT = 166;
    private static final int SPARE = 3;
    /** The minimum, 4:3 windows, 1280x720 and 854x480, 1920x1080 at automatic scale, then larger ones. */
    private static final int[][] WINDOWS = {
        {320, 240}, {320, 256}, {341, 256}, {387, 240}, {388, 240}, {427, 240}, {480, 270}, {640, 360}, {1920, 1080}};

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static void assertOnScreen(int count, int width, int height, int top) {
        int left = (width - PANEL_WIDTH) / 2;
        PatternButtonGrid grid = PatternButtonGrid.fit(count, left, height - top);
        for (int i = 0; i < count; i++) {
            int x = left + grid.x(i);
            int y = top + grid.y(i);
            assertTrue(x >= 0 && x + PatternButtonGrid.BUTTON_SIZE <= left
                            && y >= 0 && y + PatternButtonGrid.BUTTON_SIZE <= height,
                    "button " + i + " of " + count + " is at " + x + ", " + y + " in a " + width + "x" + height
                            + " window with the panel at " + left + ", " + top);
        }
    }

    @Test
    void everyButtonIsOnScreen() {
        // The Part Builder shows only the patterns in its chest, so every smaller count happens too.
        for (int count = 1; count <= StencilTableMenu.PATTERNS.size() + SPARE; count++) {
            for (int[] window : WINDOWS) {
                assertOnScreen(count, window[0], window[1], (window[1] - PANEL_HEIGHT) / 2);
                assertOnScreen(count, window[0], window[1], StationScreen.centreWithTabStrip(window[1], PANEL_HEIGHT));
            }
        }
    }

    @Test
    void theGridStaysAboveTheRecipeViewersCornerButtons() {
        int count = StencilTableMenu.PATTERNS.size();
        for (int height : new int[] {240, 270, 360}) {
            for (int top : new int[] {(height - PANEL_HEIGHT) / 2, StationScreen.centreWithTabStrip(height, PANEL_HEIGHT)}) {
                int left = (427 - PANEL_WIDTH) / 2;
                int bottom = top + PatternButtonGrid.fit(count, left, height - top).height();
                assertTrue(bottom <= height - PatternButtonGrid.VIEWER_BUTTONS,
                        "the grid ends at " + bottom + " in a window " + height + "px high");
            }
        }
    }

    @Test
    void theGapsOnlyShrinkWhenTheWindowIsTooSmallForThem() {
        int count = StencilTableMenu.PATTERNS.size();
        int tabsTop = StationScreen.centreWithTabStrip(240, PANEL_HEIGHT);
        assertEquals(new PatternButtonGrid(count, 5, 4), PatternButtonGrid.fit(count, 125, 240 - 37));
        assertEquals(new PatternButtonGrid(count, 5, 2), PatternButtonGrid.fit(count, 125, 240 - tabsTop));
        assertEquals(new PatternButtonGrid(count, 4, 0), PatternButtonGrid.fit(count, 72, 240 - 37));
    }
}
