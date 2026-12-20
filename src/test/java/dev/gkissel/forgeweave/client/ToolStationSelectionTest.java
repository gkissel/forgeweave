package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import dev.gkissel.forgeweave.menu.ToolStationTabs;

/** Issue #733: the selection grid's paging, upstream 1.20 {@code SideButtonsWidgetPaged}'s rules. */
class ToolStationSelectionTest {
    private static final ToolStationSelection GRID = new ToolStationSelection(6, 4);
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
        assertEquals(ToolStationSelection.MAX_ROWS, GRID.rowsOn(0, count));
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

    /**
     * Going through the pages one by one shows every tool once, at 320x240 and up, and every button,
     * arrow and beam end is inside the window and clear of the recipe viewer's corner buttons.
     */
    @Test
    void everyToolHasAButtonOnScreen() {
        // The Tool Forge shows every tab and the Tool Station fewer, so this covers both.
        for (int count = 1; count <= ToolStationTabs.TABS.size() + 3; count++) {
            for (int[] window : PatternButtonGridTest.WINDOWS) {
                int left = (window[0] - PANEL_WIDTH) / 2;
                ToolStationSelection grid = ToolStationSelection.fit(left);
                int top = StationScreen.centreWithTabStrip(window[1], PANEL_HEIGHT);
                String where = count + " tools in a " + window[0] + "x" + window[1] + " window";
                assertTrue(left + grid.x(0) - ToolStationSelection.BEAM_END_W >= 0, where + ": " + grid);
                assertTrue(grid.x(grid.columns() - 1) + ToolStationSelection.BUTTON_SIZE <= -ToolStationSelection.PANEL_GAP, where);
                int seen = 0;
                for (int page = 0; page < grid.pageCount(count); page++) {
                    assertTrue(top + grid.bottom(page, count) <= window[1] - PatternButtonGrid.VIEWER_BUTTONS, where);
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
        }
    }

    @Test
    void theGridOnlyShrinksWhenTheWindowIsTooNarrow() {
        assertEquals(GRID, ToolStationSelection.fit(152), "1920x1080");
        assertEquals(GRID, ToolStationSelection.fit(132), "the narrowest window it fits");
        assertEquals(new ToolStationSelection(6, 2), ToolStationSelection.fit(125), "1280x720");
        assertEquals(new ToolStationSelection(3, 4), ToolStationSelection.fit(72), "320x240");
    }
}
