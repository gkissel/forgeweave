package dev.gkissel.forgeweave.client;

import net.minecraft.client.gui.navigation.ScreenRectangle;

/**
 * Where everything on the {@link PlannerScreen} goes (issue #1257), as plain rectangles so
 * {@code PlannerLayoutTest} can check that none of them overlap or leave the window.
 *
 * <p>The arrangement is the Tool Station's: the tool buttons hang off the panel's left, the stats off
 * its right, and the panel carries a row of tabs. A window too narrow for all three (the smallest
 * one vanilla scales to is 320x240) drops the left column, and the tool buttons become a tab of
 * their own.
 *
 * @param compact whether the tool buttons share the panel instead of having their own column
 */
record PlannerLayout(boolean compact, ScreenRectangle panel, ScreenRectangle tools, ScreenRectangle info,
        ScreenRectangle title, ScreenRectangle pin,
        ScreenRectangle preview, ScreenRectangle parts, ScreenRectangle modifiers, ScreenRectangle filter,
        ScreenRectangle sort,
        ScreenRectangle picker, ScreenRectangle blueprint,
        ScreenRectangle name, ScreenRectangle save, ScreenRectangle delete, ScreenRectangle bookmarks,
        ScreenRectangle code, ScreenRectangle export, ScreenRectangle importCode, ScreenRectangle status) {

    static final int PANEL_W = 176;
    /** The tab row above the panel, {@link StationScreen}'s own 28px. */
    static final int TAB_STRIP = 28;
    static final int TAB_W = 26;
    private static final int TAB_X = 4;
    private static final int TAB_PITCH = 27;
    static final int TOOL_CELL = 20;
    static final int LIST_ROW = 11;
    static final int PART_ROWS = 3;
    static final int PART_H = 18;
    /** The {@link ToolStationScreen#beam} that caps a side column reaches this far past it each way. */
    static final int BEAM_END = 2;

    private static final int TOOLS_W = 5 * TOOL_CELL;
    private static final int TOOLS_TOP = 9;
    private static final int INFO_TOP = 11;
    private static final int GAP = 4;
    private static final int COMPACT_W = PANEL_W + GAP + InfoPanel.WIDTH + BEAM_END;
    private static final int FULL_W = BEAM_END + TOOLS_W + GAP + COMPACT_W;
    private static final int MARGIN = 4;
    private static final int MIN_PANEL_H = 200;
    private static final int MAX_PANEL_H = 260;

    private static final int INSET = 7;
    private static final int CONTENT_W = PANEL_W - INSET * 2;
    private static final int CONTROL_H = 16;
    private static final int SPACE = 2;
    private static final int PIN_W = 44;
    private static final int PREVIEW_W = 66;
    private static final int SORT_W = 76;
    private static final int SAVE_W = 40;
    private static final int DELETE_W = 44;
    private static final int STATUS_H = 18;

    static PlannerLayout of(int width, int height) {
        boolean compact = width < FULL_W + MARGIN * 2;
        int panelH = Math.clamp(height - TAB_STRIP - MARGIN * 2, MIN_PANEL_H, MAX_PANEL_H);
        int left = (width - (compact ? COMPACT_W : FULL_W)) / 2;
        int px = compact ? left : left + BEAM_END + TOOLS_W + GAP;
        int py = TAB_STRIP + (height - TAB_STRIP - panelH) / 2;
        int bottom = py + panelH - INSET;
        int x = px + INSET;

        int y = py + INSET;
        ScreenRectangle title = rect(x, y, CONTENT_W - PIN_W - SPACE, CONTROL_H);
        ScreenRectangle pin = rect(x + CONTENT_W - PIN_W, y, PIN_W, CONTROL_H);
        y += CONTROL_H + GAP;
        ScreenRectangle tools = compact
                ? rect(x + (CONTENT_W - 8 * TOOL_CELL) / 2, y, 8 * TOOL_CELL, bottom - y)
                : rect(left + BEAM_END, py + TOOLS_TOP, TOOLS_W, panelH - TOOLS_TOP);

        int partsX = x + PREVIEW_W + GAP;
        int partsH = PART_ROWS * PART_H;
        int previewH = partsH + PART_H; // the parts, and the Modifiers button under them
        int filterY = y + previewH + GAP;
        int pickerY = filterY + CONTROL_H + SPACE;
        int blueprintY = bottom - CONTROL_H;

        int listY = y + CONTROL_H + SPACE;
        int statusY = bottom - STATUS_H;
        int exportY = statusY - SPACE - CONTROL_H;
        int codeY = exportY - SPACE - CONTROL_H;
        int deleteX = x + CONTENT_W - DELETE_W;
        int saveX = deleteX - SPACE - SAVE_W;
        int half = (CONTENT_W - SPACE) / 2;

        return new PlannerLayout(compact, rect(px, py, PANEL_W, panelH), tools,
                rect(px + PANEL_W + GAP, py + INFO_TOP, InfoPanel.WIDTH, panelH - INFO_TOP),
                title, pin,
                rect(x, y, PREVIEW_W, previewH),
                rect(partsX, y, x + CONTENT_W - partsX, partsH),
                rect(partsX, y + partsH, x + CONTENT_W - partsX, PART_H),
                rect(x, filterY, CONTENT_W - SORT_W - SPACE, CONTROL_H),
                rect(x + CONTENT_W - SORT_W, filterY, SORT_W, CONTROL_H),
                rect(x, pickerY, CONTENT_W, blueprintY - SPACE - pickerY),
                rect(x, blueprintY, CONTENT_W, CONTROL_H),
                rect(x, y, saveX - SPACE - x, CONTROL_H),
                rect(saveX, y, SAVE_W, CONTROL_H),
                rect(deleteX, y, DELETE_W, CONTROL_H),
                rect(x, listY, CONTENT_W, codeY - SPACE - listY),
                rect(x, codeY, CONTENT_W, CONTROL_H),
                rect(x, exportY, half, CONTROL_H),
                rect(x + half + SPACE, exportY, half, CONTROL_H),
                rect(x, statusY, CONTENT_W, STATUS_H));
    }

    /** The part of the tab at {@code index} that stands above the panel. */
    ScreenRectangle tab(int index) {
        return rect(panel.left() + TAB_X + index * TAB_PITCH, panel.top() - TAB_STRIP, TAB_W, TAB_STRIP);
    }

    /** The part buttons: one column of up to three, or pairs that share out the same height for more. */
    Cells partCells(int count) {
        if (count <= PART_ROWS) {
            return new Cells(parts, parts.width(), PART_H, count);
        }
        return new Cells(parts, parts.width() / 2, parts.height() / Math.ceilDiv(count, 2), count);
    }

    private static ScreenRectangle rect(int x, int y, int width, int height) {
        return new ScreenRectangle(x, y, width, height);
    }

    /**
     * Equal cells filling {@code area} row by row, scrolled by whole rows. Once they overflow, a
     * strip on the right is kept free for the slider.
     */
    record Cells(ScreenRectangle area, int cellW, int cellH, int count) {
        static final int SLIDER_STRIP = InfoPanel.SLIDER_W + 2;

        private int columnsIn(int width) {
            return Math.max(1, width / cellW);
        }

        int visibleRows() {
            return Math.max(1, area.height() / cellH);
        }

        boolean overflows() {
            return rows(columnsIn(area.width())) > visibleRows();
        }

        private int usableWidth() {
            return overflows() ? area.width() - SLIDER_STRIP : area.width();
        }

        int columns() {
            return columnsIn(usableWidth());
        }

        private int rows(int columns) {
            return (count + columns - 1) / columns;
        }

        int maxScroll() {
            return overflows() ? rows(columns()) - visibleRows() : 0;
        }

        int firstIndex(int scroll) {
            return scroll * columns();
        }

        int endIndex(int scroll) {
            return Math.min(count, (scroll + visibleRows()) * columns());
        }

        ScreenRectangle cell(int index, int scroll) {
            int columns = columns();
            return rect(area.left() + index % columns * cellW, area.top() + (index / columns - scroll) * cellH,
                    Math.min(cellW, usableWidth()), cellH);
        }

        /** The cell under the cursor, or -1. */
        int indexAt(double mouseX, double mouseY, int scroll) {
            for (int i = firstIndex(scroll); i < endIndex(scroll); i++) {
                ScreenRectangle cell = cell(i, scroll);
                if (mouseX >= cell.left() && mouseX < cell.right() && mouseY >= cell.top() && mouseY < cell.bottom()) {
                    return i;
                }
            }
            return -1;
        }

        /** {@code scroll} moved no further than it takes to show cell {@code index}. */
        int scrollTo(int index, int scroll) {
            int row = index / columns();
            return Math.clamp(scroll, Math.max(0, row - visibleRows() + 1), Math.max(0, Math.min(row, maxScroll())));
        }
    }
}
