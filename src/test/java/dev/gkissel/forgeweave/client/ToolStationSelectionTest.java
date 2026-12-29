package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.server.Bootstrap;

import dev.gkissel.forgeweave.menu.ToolStationTabs;

/** The selection grid on one page, the armor stand's place, and issue #733's paging for what does not fit. */
class ToolStationSelectionTest {
    private static final ToolStationSelection GRID = new ToolStationSelection(6, 4, ToolStationSelection.PAGED_ROWS);
    private static final int PANEL_WIDTH = 176;
    private static final int PANEL_HEIGHT = 174;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void oneShortPageHidesTheArrows() {
        assertEquals(1, GRID.pageCount(GRID.pageSize()));
        assertFalse(GRID.paged(GRID.pageSize()));
        assertEquals(0, GRID.endIndex(0, 0));
        assertEquals(0, GRID.rowsOn(0, 0));
    }

    @Test
    void anOverflowingRosterPages() {
        int count = GRID.pageSize() + 7;
        assertTrue(GRID.paged(count));
        assertEquals(2, GRID.pageCount(count));
        assertEquals(0, GRID.firstIndex(0));
        assertEquals(GRID.pageSize(), GRID.endIndex(0, count));
        assertEquals(GRID.pageSize(), GRID.firstIndex(1));
        assertEquals(count, GRID.endIndex(1, count));
        assertEquals(ToolStationSelection.PAGED_ROWS, GRID.rowsOn(0, count));
        assertEquals(2, GRID.rowsOn(1, count), "7 buttons over 6 columns is two rows");
    }

    @Test
    void theSelectedTabsPageIsFoundAndClamped() {
        int count = GRID.pageSize() + 7;
        assertEquals(0, GRID.pageOf(GRID.pageSize() - 1));
        assertEquals(1, GRID.pageOf(GRID.pageSize()));
        assertEquals(0, GRID.pageOf(-1), "an unlisted tab lands on the first page");
        assertEquals(1, GRID.clampPage(5, count));
        assertEquals(0, GRID.clampPage(-1, count));
        assertEquals(0, GRID.clampPage(3, 2));
    }

    /** The window sizes players use, in screen pixels. */
    private static final int[][] SCREENS = {{854, 480}, {1280, 720}, {1366, 768}, {1600, 900},
        {1680, 1050}, {1920, 1080}, {1920, 1200}, {2560, 1440}, {2560, 1600}, {3440, 1440}, {3840, 2160}};
    /** Tools from addons on top of our own. */
    private static final int ADDON_TOOLS = 20;

    /** Vanilla {@code Window#calculateScale}, with 0 for auto, and what it leaves of the screen. */
    private static int[] scaled(int[] screen, int setting) {
        int scale = 1;
        while (scale != setting && screen[0] / (scale + 1) >= 320 && screen[1] / (scale + 1) >= 240) {
            scale++;
        }
        return new int[] {Math.ceilDiv(screen[0], scale), Math.ceilDiv(screen[1], scale)};
    }

    /** The panel's top without station tabs above it, then with them. */
    private static int[] tops(int windowHeight) {
        return new int[] {(windowHeight - PANEL_HEIGHT) / 2, StationScreen.centreWithTabStrip(windowHeight, PANEL_HEIGHT)};
    }

    /**
     * No tool, and above all neither armor button, is behind an arrow in an ordinary window. The Tool
     * Forge shows every tab and the Tool Station fewer, so counting up to all of them covers both.
     */
    @Test
    void everyToolIsOnOnePageInTheUsualWindows() {
        for (int[] screen : SCREENS) {
            for (int setting : new int[] {0, 1, 2, 3, 4}) {
                int[] window = scaled(screen, setting);
                int left = (window[0] - PANEL_WIDTH) / 2;
                for (int top : tops(window[1])) {
                    for (int count = 1; count <= ToolStationTabs.TABS.size(); count++) {
                        String where = count + " tools at " + screen[0] + "x" + screen[1] + ", GUI scale " + setting;
                        assertFalse(ToolStationSelection.fit(count, left, window[1] - top, false).paged(count), where);
                        assertFalse(ToolStationSelection.fit(count, left, window[1] - top, true).paged(count),
                                where + ", with a chest beside the station");
                    }
                }
            }
        }
    }

    /** The stand has a place in every window, and no button, arrow or panel is under it. */
    @Test
    void theStandCoversNothing() {
        for (int count = 1; count <= ToolStationTabs.TABS.size() + ADDON_TOOLS; count++) {
            for (int[] window : PatternButtonGridTest.WINDOWS) {
                int left = (window[0] - PANEL_WIDTH) / 2;
                for (int top : tops(window[1])) {
                    ToolStationSelection grid = ToolStationSelection.fit(count, left, window[1] - top, false);
                    ToolStationSelection.Stand stand = grid.stand(count, left, window[1] - top);
                    String where = count + " tools in a " + window[0] + "x" + window[1] + " window: " + grid + ", " + stand;
                    assertNotNull(stand, where);
                    Rect2i box = stand.box();
                    assertTrue(left + box.getX() >= 0 && box.getX() + box.getWidth() <= 0, where);
                    assertTrue(top + box.getY() + box.getHeight() <= window[1], where);
                    for (int i = 0; i < count; i++) {
                        assertClear(box, grid.x(i), grid.y(i), where);
                    }
                    if (grid.paged(count)) {
                        assertClear(box, grid.x(0), grid.arrowsY(), where);
                        assertClear(box, grid.x(grid.columns() - 1), grid.arrowsY(), where);
                    }
                }
            }
        }
    }

    private static void assertClear(Rect2i box, int x, int y, String where) {
        int size = ToolStationSelection.BUTTON_SIZE;
        assertTrue(x + size <= box.getX() || box.getX() + box.getWidth() <= x
                || y + size <= box.getY() || box.getY() + box.getHeight() <= y, where + ": covers " + x + ", " + y);
    }

    /** At the Tool Forge the stand stands at full size right of the last row, beside the armor buttons. */
    @Test
    void theStandFillsTheEmptyEndOfTheLastRow() {
        int count = 33;
        for (int[] window : new int[][] {{427, 240}, {480, 270}, {640, 360}, {1280, 720}}) {
            int left = (window[0] - PANEL_WIDTH) / 2;
            int down = window[1] - StationScreen.centreWithTabStrip(window[1], PANEL_HEIGHT);
            ToolStationSelection grid = ToolStationSelection.fit(count, left, down, false);
            ToolStationSelection.Stand stand = grid.stand(count, left, down);
            assertEquals(StandPreview.SCALE, stand.scale());
            assertEquals(ToolStationSelection.STAND_Y, stand.y());
            assertTrue(stand.box().getX() > grid.x(count - 1) + ToolStationSelection.BUTTON_SIZE, stand.toString());
        }
        // The Tool Station's four rows leave upstream's own spot free.
        ToolStationSelection station = ToolStationSelection.fit(20, 152, 208, false);
        assertEquals(new ToolStationSelection.Stand(ToolStationSelection.STAND_X, ToolStationSelection.STAND_Y,
                StandPreview.SCALE, 65), station.stand(20, 152, 208));
    }

    /**
     * Going through the pages one by one shows every tool once, at 320x240 and up, and every button,
     * arrow and beam end is inside the window, above a neighbour's inventory and clear of the recipe
     * viewer's corner buttons.
     */
    @Test
    void everyToolHasAButtonOnScreen() {
        for (int count = 1; count <= ToolStationTabs.TABS.size() + ADDON_TOOLS; count++) {
            for (int[] window : PatternButtonGridTest.WINDOWS) {
                for (int top : tops(window[1])) {
                    for (boolean sidePanel : new boolean[] {false, true}) {
                        assertEveryButtonOnScreen(count, window, top, sidePanel);
                    }
                }
            }
        }
    }

    private static void assertEveryButtonOnScreen(int count, int[] window, int top, boolean sidePanel) {
        int left = (window[0] - PANEL_WIDTH) / 2;
        ToolStationSelection grid = ToolStationSelection.fit(count, left, window[1] - top, sidePanel);
        String where = count + " tools in a " + window[0] + "x" + window[1] + " window: " + grid;
        assertTrue(left + grid.x(0) - ToolStationSelection.BEAM_END_W >= 0, where);
        assertTrue(grid.x(grid.columns() - 1) + ToolStationSelection.BUTTON_SIZE <= -ToolStationSelection.PANEL_GAP, where);
        int seen = 0;
        for (int page = 0; page < grid.pageCount(count); page++) {
            assertTrue(top + grid.bottom(page, count) <= window[1] - PatternButtonGrid.VIEWER_BUTTONS, where);
            assertTrue(!sidePanel || grid.bottom(page, count) <= ToolStationSelection.SIDE_PANEL_TOP, where);
            Set<List<Integer>> places = new HashSet<>();
            for (int i = grid.firstIndex(page); i < grid.endIndex(page, count); i++) {
                assertEquals(seen++, i, where);
                assertEquals(page, grid.pageOf(i), where);
                assertTrue(places.add(List.of(grid.x(i), grid.y(i))), where + ": two buttons in one place");
                assertTrue(left + grid.x(i) >= 0 && grid.y(i) + ToolStationSelection.BUTTON_SIZE <= grid.bottom(page, count), where);
            }
        }
        assertEquals(count, seen, where);
    }

    @Test
    void theGridOnlyShrinksWhenTheWindowIsTooSmall() {
        assertEquals(new ToolStationSelection(6, 4, 6), ToolStationSelection.fit(33, 152, 208, false), "1920x1080");
        assertEquals(new ToolStationSelection(6, 2, 6), ToolStationSelection.fit(33, 125, 193, false), "1280x720");
        assertEquals(new ToolStationSelection(6, 2, 4), ToolStationSelection.fit(46, 125, 193, false), "1280x720 with 13 tools more");
        assertEquals(new ToolStationSelection(5, 0, 7), ToolStationSelection.fit(33, 104, 193, false), "1920x1200");
        assertEquals(new ToolStationSelection(6, 4, 7), ToolStationSelection.fit(42, 232, 253, false), "GUI scale 3 with 9 tools more");
        assertEquals(new ToolStationSelection(3, 4, 4), ToolStationSelection.fit(33, 72, 193, false), "320x240");
    }
}
