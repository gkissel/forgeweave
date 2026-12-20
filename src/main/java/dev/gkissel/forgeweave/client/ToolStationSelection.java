package dev.gkissel.forgeweave.client;

/**
 * The Tool Station's tool-selection grid (issue #733): the paging arithmetic of upstream 1.20's
 * {@code SideButtonsWidgetPaged} -- at most {@link #MAX_ROWS} rows a page, previous/next arrows only
 * once the roster overflows one page (NOTICE.md) -- and where each button goes, in GUI pixels from
 * the panel's top-left corner. Pure integers so {@code ToolStationSelectionTest} can pin it without a
 * client; {@link ToolStationScreen} draws it.
 *
 * <p>Upstream caps a page at eight rows. Four here: the station panel is 174px tall and the arrow
 * row plus the side-inventory panel ({@code ToolStationMenu#SIDE_PANEL_Y}) have to fit under the
 * grid, which eight 22px rows never could.
 *
 * <p>The grid is {@link #COLUMNS} wide with {@link #SPACING}px gaps. A window without room for that
 * gets narrower gaps, then fewer columns, and the pages hold whatever no longer fits.
 */
record ToolStationSelection(int columns, int spacing) {
    static final int COLUMNS = 6;
    static final int MAX_ROWS = 4;
    static final int BUTTON_SIZE = 18;
    private static final int SPACING = 4;
    static final int BUTTONS_Y = 9;
    /** Upstream's {@code buttons.xOffset = -2}: the gap between the grid and the panel. */
    static final int PANEL_GAP = 2;
    /** How far the beam above the grid reaches past it on each side. */
    static final int BEAM_END_W = 2;

    /** The most columns, and then the widest gaps, that fit in the {@code roomLeft} pixels beside the panel. */
    static ToolStationSelection fit(int roomLeft) {
        for (int columns = COLUMNS; columns > 1; columns--) {
            for (int spacing = SPACING; spacing >= 0; spacing--) {
                ToolStationSelection grid = new ToolStationSelection(columns, spacing);
                if (BEAM_END_W + grid.width() + PANEL_GAP <= roomLeft) {
                    return grid;
                }
            }
        }
        return new ToolStationSelection(1, SPACING);
    }

    int pageSize() {
        return columns * MAX_ROWS;
    }

    int pageCount(int count) {
        return Math.max(1, (count + pageSize() - 1) / pageSize());
    }

    /** Whether the arrows show at all: upstream hides both while one page holds everything. */
    boolean paged(int count) {
        return count > pageSize();
    }

    /** The page holding roster position {@code index}. */
    int pageOf(int index) {
        return Math.max(0, index) / pageSize();
    }

    int clampPage(int page, int count) {
        return Math.clamp(page, 0, pageCount(count) - 1);
    }

    /** First roster position on {@code page}. */
    int firstIndex(int page) {
        return page * pageSize();
    }

    /** One past the last roster position on {@code page}. */
    int endIndex(int page, int count) {
        return Math.min(firstIndex(page) + pageSize(), count);
    }

    /** Rows the grid draws on {@code page}. */
    int rowsOn(int page, int count) {
        int shown = endIndex(page, count) - firstIndex(page);
        return shown <= 0 ? 0 : (shown - 1) / columns + 1;
    }

    int width() {
        return columns * (BUTTON_SIZE + spacing) - spacing;
    }

    /** Position of roster position {@code index}, on whichever page holds it. */
    int x(int index) {
        return -width() - PANEL_GAP + index % columns * (BUTTON_SIZE + spacing);
    }

    int y(int index) {
        return BUTTONS_Y + index % pageSize() / columns * (BUTTON_SIZE + spacing);
    }

    /** The arrow row, under the last row a page can have. */
    int arrowsY() {
        return BUTTONS_Y + MAX_ROWS * (BUTTON_SIZE + spacing);
    }

    /** Where the grid ends on {@code page}, the arrow row included when there is one. */
    int bottom(int page, int count) {
        return paged(count)
                ? arrowsY() + BUTTON_SIZE
                : BUTTONS_Y + rowsOn(page, count) * (BUTTON_SIZE + spacing) - spacing;
    }
}
