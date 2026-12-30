package dev.gkissel.forgeweave.client;

import javax.annotation.Nullable;

import net.minecraft.client.renderer.Rect2i;

import dev.gkissel.forgeweave.menu.SideInventorySlots;
import dev.gkissel.forgeweave.menu.ToolStationMenu;

/**
 * The Tool Station's tool-selection grid (issue #733): where each button goes, in GUI pixels from the
 * panel's top-left corner, and where the armor stand goes beside or under it. Pure integers so
 * {@code ToolStationSelectionTest} can pin it without a client; {@link ToolStationScreen} draws it.
 *
 * <p>The whole roster goes on one page whenever {@link #fit} finds room for it and for the stand, so
 * that no tool hides behind an arrow and no button moves when the stand appears. Only a window too
 * small for that, or a roster made much longer by addons, falls back to the paging arithmetic of
 * upstream 1.20's {@code SideButtonsWidgetPaged} (NOTICE.md): {@link #PAGED_ROWS} rows a page and
 * previous/next arrows under them.
 *
 * <p>The grid is {@link #COLUMNS} wide with {@link #SPACING}px gaps. A window without room for that
 * gets narrower gaps, then fewer columns.
 *
 * @param rows the most rows a page has
 */
record ToolStationSelection(int columns, int spacing, int rows) {
    static final int COLUMNS = 6;
    /** What a page holds once there is more than one: the arrow row and the stand still fit under it. */
    static final int PAGED_ROWS = 4;
    static final int BUTTON_SIZE = 18;
    private static final int SPACING = 4;
    /** Buttons whose frames overlap up to the icons, the last resort before a second page beside a neighbour's inventory. */
    private static final int SHARED_FRAMES = -2;
    static final int BUTTONS_Y = 9;
    /** Upstream's {@code buttons.xOffset = -2}: the gap between the grid and the panel. */
    static final int PANEL_GAP = 2;
    /** How far the beam above the grid reaches past it on each side. */
    static final int BEAM_END_W = 2;
    /** Where a neighbour's inventory starts, on the same edge as the grid. */
    static final int SIDE_PANEL_TOP = ToolStationMenu.SIDE_PANEL_Y - SideInventorySlots.SLOT_INSET;

    /**
     * Where upstream 1.20's {@code TinkerStationScreen#init} puts the stand's feet (issue #1043): it
     * calls {@code setupArmorStandPreview(-55, 195, 35)} against a 184px panel, so 55px left of the
     * panel and 11px below its bottom edge. The 11 is measured from this panel's own 174px bottom.
     */
    static final int STAND_X = -55;
    static final int STAND_Y = 174 + 11;
    private static final int STAND_GAP = 2;
    /** Three buttons without gaps: enough for a heavy chestplate at full size. */
    private static final int STAND_MIN_WIDTH = 3 * BUTTON_SIZE;
    /** What is left under seven rows without gaps in a 240px window, which is 1920x1200 at automatic scale. */
    private static final int STAND_MIN_SCALE = 26;

    /** The stand's feet, its size, and how wide its grab box may be. */
    record Stand(int x, int y, int scale, int width) {
        Rect2i box() {
            return StandPreview.box(x, y, scale, width);
        }
    }

    /**
     * The grid for {@code count} buttons: the most columns, and then the widest gaps, that put them
     * all on one page. If nothing does, beside a neighbour's inventory frames that overlap, and
     * then the most that fit beside the panel, in pages.
     *
     * @param roomLeft the pixels beside the panel
     * @param roomDown the pixels from the panel's top to the bottom of the window
     * @param sidePanel whether a neighbour's inventory takes the place under the grid, and the stand's
     */
    static ToolStationSelection fit(int count, int roomLeft, int roomDown, boolean sidePanel) {
        ToolStationSelection onePage = onePage(count, roomLeft, roomDown, sidePanel, SPACING, 0);
        if (onePage == null && sidePanel) {
            onePage = onePage(count, roomLeft, roomDown, sidePanel, -1, SHARED_FRAMES);
        }
        if (onePage != null) {
            return onePage;
        }
        for (int columns = COLUMNS; columns > 1; columns--) {
            for (int spacing = SPACING; spacing >= 0; spacing--) {
                ToolStationSelection grid = new ToolStationSelection(columns, spacing, PAGED_ROWS);
                if (grid.fitsBeside(roomLeft)) {
                    return grid;
                }
            }
        }
        return new ToolStationSelection(1, SPACING, PAGED_ROWS);
    }

    /** The grid with the most columns, and then the widest of these gaps, that has every button on it. */
    @Nullable
    private static ToolStationSelection onePage(int count, int roomLeft, int roomDown, boolean sidePanel, int widest,
            int narrowest) {
        for (int columns = COLUMNS; columns > 1; columns--) {
            for (int spacing = widest; spacing >= narrowest; spacing--) {
                ToolStationSelection grid = new ToolStationSelection(columns, spacing,
                        Math.max(1, (count + columns - 1) / columns));
                int floor = sidePanel ? SIDE_PANEL_TOP : roomDown - PatternButtonGrid.VIEWER_BUTTONS;
                if (grid.fitsBeside(roomLeft) && grid.bottom(0, count) <= floor
                        && (sidePanel || grid.stand(count, roomLeft, roomDown) != null)) {
                    return grid;
                }
            }
        }
        return null;
    }

    private boolean fitsBeside(int roomLeft) {
        return BEAM_END_W + width() + PANEL_GAP <= roomLeft;
    }

    /**
     * Where the armor stand goes: upstream's spot if the grid ends above it, else the empty places
     * after the last button, else under the grid beside the panel, away from the recipe viewer's
     * buttons in the window's corner.
     *
     * @return {@code null} if no place holds it without covering a button
     */
    @Nullable
    Stand stand(int count, int roomLeft, int roomDown) {
        int fullHeight = StandPreview.box(0, 0, StandPreview.SCALE).getHeight();
        int fullWidth = StandPreview.box(0, 0, StandPreview.SCALE).getWidth();
        int upstreamBottom = STAND_Y + StandPreview.GRAB_DROP;
        int x = Math.max(STAND_X, fullWidth / 2 - roomLeft);
        int under = bottom(0, count) + STAND_GAP;
        if (under + fullHeight <= upstreamBottom) {
            return new Stand(x, STAND_Y, StandPreview.SCALE, fullWidth);
        }
        if (!paged(count)) {
            int free = columns * rows - count;
            int room = free * (BUTTON_SIZE + spacing) - spacing;
            int scale = Math.min(StandPreview.SCALE, (upstreamBottom - y(count - 1)) / 2);
            if (room >= STAND_MIN_WIDTH && scale >= STAND_MIN_SCALE) {
                return new Stand(-PANEL_GAP - room / 2, STAND_Y, scale, Math.min(fullWidth, room));
            }
        }
        int bottom = Math.min(under + fullHeight, Math.max(upstreamBottom, roomDown - PatternButtonGrid.VIEWER_BUTTONS));
        int scale = Math.min(StandPreview.SCALE, (bottom - under) / 2);
        int width = StandPreview.box(0, 0, scale).getWidth();
        return scale < STAND_MIN_SCALE ? null
                : new Stand(-PANEL_GAP - (width + 1) / 2, bottom - StandPreview.GRAB_DROP, scale, width);
    }

    int pageSize() {
        return columns * rows;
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
        return BUTTONS_Y + rows * (BUTTON_SIZE + spacing);
    }

    /** Where the grid ends on {@code page}, the arrow row included when there is one. */
    int bottom(int page, int count) {
        return paged(count)
                ? arrowsY() + BUTTON_SIZE
                : BUTTONS_Y + rowsOn(page, count) * (BUTTON_SIZE + spacing) - spacing;
    }
}
