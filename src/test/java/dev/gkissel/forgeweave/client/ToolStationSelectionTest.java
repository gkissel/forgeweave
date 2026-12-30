package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntPredicate;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.server.Bootstrap;

import dev.gkissel.forgeweave.menu.ToolStationTabs;

/** The selection grid on one page, the armor stand's place, and issue #733's paging for what does not fit. */
class ToolStationSelectionTest {
    /** Six columns of four rows, two pages of which the second has 7 buttons. */
    private static final ToolStationSelection GRID = ToolStationSelection.paged(31, 6, 4, slot -> false);
    private static final int PANEL_WIDTH = 176;
    private static final int PANEL_HEIGHT = 174;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void oneShortPageHidesTheArrows() {
        ToolStationSelection full = ToolStationSelection.paged(24, 6, 4, slot -> false);
        assertEquals(1, full.pageCount());
        assertFalse(full.paged());
        ToolStationSelection empty = ToolStationSelection.paged(0, 6, 4, slot -> false);
        assertEquals(0, empty.endIndex(0));
        assertEquals(0, empty.rowsOn(0));
    }

    @Test
    void anOverflowingRosterPages() {
        assertTrue(GRID.paged());
        assertEquals(2, GRID.pageCount());
        assertEquals(0, GRID.firstIndex(0));
        assertEquals(24, GRID.endIndex(0));
        assertEquals(24, GRID.firstIndex(1));
        assertEquals(31, GRID.endIndex(1));
        assertEquals(4, GRID.rowsOn(0));
        assertEquals(2, GRID.rowsOn(1), "7 buttons over 6 columns is two rows");
        assertEquals(GRID.x(0), GRID.x(24), "each page starts in the first column");
        assertEquals(GRID.y(0), GRID.y(24), "each page starts in the first row");
    }

    @Test
    void theSelectedTabsPageIsFoundAndClamped() {
        assertEquals(0, GRID.pageOf(23));
        assertEquals(1, GRID.pageOf(24));
        assertEquals(0, GRID.pageOf(-1), "an unlisted tab lands on the first page");
        assertEquals(1, GRID.clampPage(5), "a page remembered from a smaller window");
        assertEquals(0, GRID.clampPage(-1));
    }

    @Test
    void aPageEndsBeforeButtonsThatBelongTogether() {
        IntPredicate together = slot -> slot > 20 && slot < 30;
        assertEquals(List.of(0, 20), ToolStationSelection.paged(40, 6, 4, together).starts());
        assertEquals(List.of(0, 24), ToolStationSelection.paged(40, 6, 4, slot -> true).starts(),
                "more of them than one page holds");
    }

    /** Both armor buttons are on one page in every window, and so are all the ranged weapons. */
    @Test
    void theRostersKindsStayTogether() {
        for (boolean forge : new boolean[] {false, true}) {
            List<Integer> tabs = ToolStationTabs.visible(forge);
            IntPredicate together = staysTogether(tabs);
            for (int[] window : PatternButtonGridTest.WINDOWS) {
                for (int top : tops(window[1])) {
                    for (boolean sidePanel : new boolean[] {false, true}) {
                        ToolStationSelection grid = ToolStationSelection.fit(tabs.size(),
                                (window[0] - PANEL_WIDTH) / 2, window[1] - top, sidePanel, together);
                        for (int slot = 1; slot < tabs.size(); slot++) {
                            if (together.test(slot)) {
                                assertEquals(grid.pageOf(slot - 1), grid.pageOf(slot),
                                        ToolStationTabs.get(tabs.get(slot)) + " in " + window[0] + "x" + window[1]);
                            }
                        }
                    }
                }
            }
        }
    }

    private static IntPredicate staysTogether(List<Integer> tabs) {
        return slot -> ToolStationTabs.onOnePage(ToolStationTabs.get(tabs.get(slot - 1)), ToolStationTabs.get(tabs.get(slot)));
    }

    /** Tools from addons on top of our own. */
    private static final int ADDON_TOOLS = 20;

    /** The panel's top without station tabs above it, then with them. */
    private static int[] tops(int windowHeight) {
        return new int[] {(windowHeight - PANEL_HEIGHT) / 2, StationScreen.centreWithTabStrip(windowHeight, PANEL_HEIGHT)};
    }

    /** The armor buttons come last, so the stand has a place on the last page in every window, and covers nothing there. */
    @Test
    void theStandCoversNothing() {
        for (int count = 1; count <= ToolStationTabs.TABS.size() + ADDON_TOOLS; count++) {
            for (int[] window : PatternButtonGridTest.WINDOWS) {
                int left = (window[0] - PANEL_WIDTH) / 2;
                for (int top : tops(window[1])) {
                    ToolStationSelection grid = ToolStationSelection.fit(count, left, window[1] - top, false, slot -> false);
                    for (int page = 0; page < grid.pageCount(); page++) {
                        ToolStationSelection.Stand stand = grid.stand(page, left, window[1] - top);
                        String where = "page " + page + " of " + count + " tools in a " + window[0] + "x" + window[1]
                                + " window: " + grid + ", " + stand;
                        if (stand == null) {
                            assertTrue(page < grid.pageCount() - 1, where);
                            continue;
                        }
                        Rect2i box = stand.box();
                        assertTrue(left + box.getX() >= 0 && box.getX() + box.getWidth() <= 0, where);
                        assertTrue(top + box.getY() + box.getHeight() <= window[1], where);
                        for (int i = grid.firstIndex(page); i < grid.endIndex(page); i++) {
                            assertClear(box, grid.x(i), grid.y(i), where);
                        }
                        if (page > 0) {
                            assertClear(box, grid.x(0), grid.arrowsY(), where);
                        }
                        if (page < grid.pageCount() - 1) {
                            assertClear(box, grid.nextArrowX(), grid.arrowsY(), where);
                        }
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

    /** A window with room for every button keeps upstream's stand, right of the last row or in its own spot. */
    @Test
    void theStandFillsTheEmptyEndOfTheLastRow() {
        ToolStationSelection forge = ToolStationSelection.fit(33, 152, 208, false, slot -> false);
        ToolStationSelection.Stand stand = forge.stand(0, 152, 208);
        assertEquals(StandPreview.SCALE, stand.scale());
        assertEquals(ToolStationSelection.STAND_Y, stand.y());
        assertTrue(stand.box().getX() > forge.x(32) + ToolStationSelection.BUTTON_SIZE, stand.toString());
        // The Tool Station's four rows leave upstream's own spot free.
        ToolStationSelection station = ToolStationSelection.fit(20, 152, 208, false, slot -> false);
        assertEquals(new ToolStationSelection.Stand(ToolStationSelection.STAND_X, ToolStationSelection.STAND_Y,
                StandPreview.SCALE, 65), station.stand(0, 152, 208));
    }

    /**
     * Going through the pages one by one shows every tool once, at 320x240 and up. Every button, arrow
     * and beam end is inside the window, above a neighbour's inventory and clear of the recipe viewer's
     * corner buttons, and no two buttons are closer than the usual gap.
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
        int pitch = ToolStationSelection.BUTTON_SIZE + ToolStationSelection.SPACING;
        ToolStationSelection grid = ToolStationSelection.fit(count, left, window[1] - top, sidePanel, slot -> false);
        String where = count + " tools in a " + window[0] + "x" + window[1] + " window: " + grid;
        assertTrue(left + grid.x(0) - ToolStationSelection.BEAM_END_W >= 0, where);
        assertEquals(-ToolStationSelection.PANEL_GAP, grid.x(0) + grid.width(), where);
        int seen = 0;
        for (int page = 0; page < grid.pageCount(); page++) {
            assertTrue(top + grid.bottom(page) <= window[1] - PatternButtonGrid.VIEWER_BUTTONS, where);
            assertTrue(!sidePanel || grid.bottom(page) <= ToolStationSelection.SIDE_PANEL_TOP, where);
            Set<List<Integer>> places = new HashSet<>();
            for (int i = grid.firstIndex(page); i < grid.endIndex(page); i++) {
                assertEquals(seen++, i, where);
                assertEquals(page, grid.pageOf(i), where);
                assertTrue(places.add(List.of(grid.x(i), grid.y(i))), where + ": two buttons in one place");
                assertEquals(0, (grid.x(i) - grid.x(0)) % pitch, where);
                assertEquals(0, (grid.y(i) - grid.y(0)) % pitch, where);
                assertTrue(grid.x(i) + ToolStationSelection.BUTTON_SIZE <= -ToolStationSelection.PANEL_GAP, where);
                assertTrue(grid.y(i) + ToolStationSelection.BUTTON_SIZE <= (grid.paged() ? grid.arrowsY() : grid.bottom(page)), where);
            }
        }
        assertEquals(count, seen, where);
    }

    @Test
    void pagesOnlyWhereTheWindowIsTooSmall() {
        assertGrid(33, 152, 208, false, 6, 6, 1, "1920x1080");
        assertGrid(33, 152, 208, true, 6, 6, 1, "1920x1080 beside a chest");
        assertGrid(33, 104, 193, false, 4, 5, 2, "1920x1200");
        assertGrid(33, 104, 193, true, 4, 5, 2, "1920x1200 beside a chest");
        assertGrid(33, 125, 193, false, 5, 5, 2, "1280x720");
        assertGrid(42, 232, 253, false, 6, 7, 1, "GUI scale 3 with 9 tools more");
        assertGrid(20, 104, 193, true, 4, 5, 1, "20 tools at 1920x1200");
    }

    private static void assertGrid(int count, int left, int down, boolean sidePanel, int columns, int rows, int pages, String where) {
        ToolStationSelection grid = ToolStationSelection.fit(count, left, down, sidePanel, slot -> false);
        assertEquals(List.of(columns, rows, pages), List.of(grid.columns(), grid.rows(), grid.pageCount()), where);
    }
}
