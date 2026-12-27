package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.server.Bootstrap;

import dev.gkissel.forgeweave.client.PlannerLayout.Cells;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;

/**
 * Issue #1257: nothing on the planner overlaps or leaves the window, at any window vanilla's scaling
 * can produce and for every tool the stations build.
 */
class PlannerLayoutTest {
    /** 1080p at scales 4 to 1, 854x480 at scale 2, a 4:3 window, both sides of the compact switch, the minimum. */
    private static final int[][] WINDOWS = {
        {320, 240}, {321, 241}, {400, 300}, {421, 240}, {422, 240}, {427, 240}, {480, 270}, {640, 360},
        {640, 480}, {960, 540}, {1920, 1080}};

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Map<String, ScreenRectangle> frame(PlannerLayout layout) {
        Map<String, ScreenRectangle> shown = new LinkedHashMap<>();
        shown.put("info", layout.info());
        shown.put("title", layout.title());
        shown.put("pin", layout.pin());
        for (int i = 0; i < (layout.compact() ? 3 : 2); i++) {
            shown.put("tab " + i, layout.tab(i));
        }
        if (!layout.compact()) {
            shown.put("tools", layout.tools());
        }
        return shown;
    }

    private static List<Map<String, ScreenRectangle>> views(PlannerLayout layout) {
        List<Map<String, ScreenRectangle>> views = new ArrayList<>();
        for (ToolAssemblyRecipes.Entry entry : ToolAssemblyRecipes.ENTRIES) {
            Map<String, ScreenRectangle> build = frame(layout);
            build.put("preview", layout.preview());
            Cells parts = layout.partCells(entry.slotCount());
            for (int i = 0; i < entry.slotCount(); i++) {
                build.put("part " + i, parts.cell(i, 0));
            }
            build.put("modifiers", layout.modifiers());
            build.put("filter", layout.filter());
            build.put("sort", layout.sort());
            build.put("picker", layout.picker());
            build.put("blueprint", layout.blueprint());
            views.add(build);
        }
        Map<String, ScreenRectangle> library = frame(layout);
        library.put("name", layout.name());
        library.put("save", layout.save());
        library.put("delete", layout.delete());
        library.put("bookmarks", layout.bookmarks());
        library.put("code", layout.code());
        library.put("export", layout.export());
        library.put("import", layout.importCode());
        library.put("status", layout.status());
        views.add(library);
        if (layout.compact()) {
            Map<String, ScreenRectangle> tools = frame(layout);
            tools.put("tools", layout.tools());
            views.add(tools);
        }
        return views;
    }

    private static boolean inside(ScreenRectangle inner, ScreenRectangle outer) {
        return inner.left() >= outer.left() && inner.top() >= outer.top()
                && inner.right() <= outer.right() && inner.bottom() <= outer.bottom();
    }

    @Test
    void nothingOverlapsOrLeavesTheWindow() {
        for (int[] window : WINDOWS) {
            PlannerLayout layout = PlannerLayout.of(window[0], window[1]);
            ScreenRectangle screen = new ScreenRectangle(0, 0, window[0], window[1]);
            for (Map<String, ScreenRectangle> view : views(layout)) {
                List<String> names = List.copyOf(view.keySet());
                for (int i = 0; i < names.size(); i++) {
                    ScreenRectangle one = view.get(names.get(i));
                    String where = names.get(i) + " " + one + " at " + window[0] + "x" + window[1];
                    assertTrue(one.width() > 0 && one.height() > 0, where + " has no size");
                    assertTrue(inside(one, screen), where + " leaves the window");
                    for (int j = i + 1; j < names.size(); j++) {
                        assertFalse(one.overlaps(view.get(names.get(j))), where + " overlaps " + names.get(j));
                    }
                }
            }
        }
    }

    @Test
    void thePanelHoldsEverythingDrawnOnIt() {
        for (int[] window : WINDOWS) {
            PlannerLayout layout = PlannerLayout.of(window[0], window[1]);
            for (Map<String, ScreenRectangle> view : views(layout)) {
                view.forEach((name, area) -> {
                    boolean outside = name.equals("info") || name.startsWith("tab")
                            || name.equals("tools") && !layout.compact();
                    assertEquals(!outside, inside(area, layout.panel()), name + " at " + window[0] + "x" + window[1]);
                });
            }
        }
    }

    @Test
    void theToolColumnGivesWayInANarrowWindow() {
        assertTrue(PlannerLayout.of(320, 240).compact());
        assertFalse(PlannerLayout.of(427, 240).compact(), "854x480 at scale 2 is the game's default window");
        assertFalse(PlannerLayout.of(480, 270).compact());
    }

    @Test
    void everyToolFitsItsGridWithoutScrolling() {
        int tools = ToolAssemblyRecipes.ENTRIES.size();
        for (int[] window : WINDOWS) {
            ScreenRectangle area = PlannerLayout.of(window[0], window[1]).tools();
            assertFalse(new Cells(area, PlannerLayout.TOOL_CELL, PlannerLayout.TOOL_CELL, tools).overflows(),
                    tools + " tools at " + window[0] + "x" + window[1]);
        }
    }

    @Test
    void partsPastTheThirdStandInPairs() {
        PlannerLayout layout = PlannerLayout.of(320, 240);
        Cells parts = layout.partCells(6);
        assertFalse(parts.overflows());
        for (int i = 0; i < 6; i++) {
            assertTrue(inside(parts.cell(i, 0), layout.parts()), "part " + i);
        }
    }

    @Test
    void aFullListScrollsToItsLastRowAndKeepsTheSliderClear() {
        Cells cells = new Cells(new ScreenRectangle(10, 20, 100, 55), 100, 11, 12);

        assertEquals(5, cells.visibleRows());
        assertEquals(7, cells.maxScroll());
        assertEquals(12, cells.endIndex(7));
        assertTrue(cells.cell(0, 0).right() <= 110 - InfoPanel.SLIDER_W, "cells run under the slider");
        assertEquals(new ScreenRectangle(10, 20, 95, 11), cells.cell(7, 7));
        assertEquals(8, cells.indexAt(15, 32, 7));
        assertEquals(-1, cells.indexAt(108, 32, 7), "the slider strip is not a row");
    }

    @Test
    void scrollingToACellMovesNoFurtherThanNeeded() {
        Cells cells = new Cells(new ScreenRectangle(0, 0, 100, 55), 100, 11, 12);

        assertEquals(0, cells.scrollTo(4, 0));
        assertEquals(1, cells.scrollTo(5, 0));
        assertEquals(7, cells.scrollTo(11, 0));
        assertEquals(2, cells.scrollTo(2, 7));
    }

    @Test
    void anEmptyListHasNothingToScrollOrHit() {
        Cells cells = new Cells(new ScreenRectangle(0, 0, 100, 55), 100, 11, 0);

        assertEquals(0, cells.maxScroll());
        assertEquals(-1, cells.indexAt(5, 5, 0));
    }
}
