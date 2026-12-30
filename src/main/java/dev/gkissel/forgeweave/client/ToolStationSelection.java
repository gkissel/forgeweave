package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

import javax.annotation.Nullable;

import net.minecraft.client.renderer.Rect2i;


/**
 * The Tool Station's tool-selection grid (issue #733): where each button goes, in GUI pixels from the
 * panel's top-left corner, and where the armor stand goes beside or under it. Pure integers so
 * {@code ToolStationSelectionTest} can pin it without a client; {@link ToolStationScreen} draws it.
 *
 * <p>The buttons always keep {@link #SPACING}px between them. The whole roster goes on one page
 * whenever {@link #fit} finds room for that; otherwise it gets the pages of upstream 1.20's {@code
 * SideButtonsWidgetPaged} (NOTICE.md), as many rows each as the window has room for, with
 * previous/next arrows under them.
 *
 * @param columns up to {@link #COLUMNS}, fewer in a narrow window
 * @param rows the most rows a page has
 * @param starts the first roster position of each page
 * @param tabs what the buttons are for. A config can change the roster while the screen is open, so whoever
 *     draws or clicks these buttons reads it from here
 */
record ToolStationSelection(int columns, int rows, List<Integer> starts, List<Integer> tabs) {
    static final int COLUMNS = 6;
    static final int BUTTON_SIZE = 18;
    static final int SPACING = 4;
    private static final int PITCH = BUTTON_SIZE + SPACING;
    static final int BUTTONS_Y = 9;
    /** Upstream's {@code buttons.xOffset = -2}: the gap between the grid and the panel. */
    static final int PANEL_GAP = 2;
    /** How far the beam above the grid reaches past it on each side. */
    static final int BEAM_END_W = 2;
    /**
     * Where upstream 1.20's {@code TinkerStationScreen#init} puts the stand's feet (issue #1043): it
     * calls {@code setupArmorStandPreview(-55, 195, 35)} against a 184px panel, so 55px left of the
     * panel and 11px below its bottom edge. The 11 is measured from this panel's own 174px bottom.
     */
    static final int STAND_X = -55;
    static final int STAND_Y = 174 + 11;
    private static final int STAND_BOTTOM = STAND_Y + StandPreview.GRAB_DROP;
    private static final int STAND_GAP = 2;
    /** Three buttons without gaps: enough for a heavy chestplate at full size. */
    private static final int STAND_MIN_WIDTH = 3 * BUTTON_SIZE;
    /** What is left beside a seventh row. Under five rows and the arrows it is 25. */
    private static final int STAND_MIN_SCALE = 24;

    /** The stand's feet, its size, and how wide its grab box may be. */
    record Stand(int x, int y, int scale, int width) {
        Rect2i box() {
            return StandPreview.box(x, y, scale, width);
        }
    }

    /**
     * The grid for {@code tabs}: one page if all the buttons fit, else pages with as many columns and rows
     * as fit. The stand only decides between two grids with equally many pages.
     *
     * @param roomLeft the pixels beside the panel
     * @param roomDown the pixels from the panel's top to the bottom of the window
     * @param staysWithPrevious whether the button at a roster position belongs on the page of the one before it
     */
    static ToolStationSelection fit(List<Integer> tabs, int roomLeft, int roomDown, IntPredicate staysWithPrevious) {
        int floor = roomDown - PatternButtonGrid.VIEWER_BUTTONS;
        int widest = Math.clamp((roomLeft - BEAM_END_W - PANEL_GAP + SPACING) / PITCH, 1, COLUMNS);
        ToolStationSelection onePage = null;
        for (int columns = widest; columns > 0; columns--) {
            ToolStationSelection grid = paged(tabs, columns, Math.max(1, Math.ceilDiv(tabs.size(), columns)), staysWithPrevious);
            if (grid.bottom(0) > floor) {
                break;
            }
            if (grid.stand(roomLeft, roomDown) != null) {
                return grid;
            }
            onePage = onePage == null ? grid : onePage;
        }
        if (onePage != null) {
            return onePage;
        }
        int most = Math.max(1, (floor - BUTTONS_Y - BUTTON_SIZE) / PITCH);
        ToolStationSelection fullest = paged(tabs, widest, most, staysWithPrevious);
        for (int rows = most; rows > 0; rows--) {
            ToolStationSelection grid = paged(tabs, widest, rows, staysWithPrevious);
            if (grid.pageCount() > fullest.pageCount()) {
                break;
            }
            if (grid.stand(roomLeft, roomDown) != null) {
                return grid;
            }
        }
        return fullest;
    }

    /** A page ends early rather than between two buttons that belong together, unless a whole page would not hold them. */
    static ToolStationSelection paged(List<Integer> tabs, int columns, int rows, IntPredicate staysWithPrevious) {
        List<Integer> starts = new ArrayList<>(List.of(0));
        while (tabs.size() - starts.getLast() > columns * rows) {
            int full = starts.getLast() + columns * rows;
            int start = full;
            while (start > starts.getLast() && staysWithPrevious.test(start)) {
                start--;
            }
            starts.add(start > starts.getLast() ? start : full);
        }
        return new ToolStationSelection(columns, rows, List.copyOf(starts), List.copyOf(tabs));
    }

    /**
     * Where the armor stand goes: upstream's spot if the grid ends above it, else the empty places
     * after the last button of the only page, else under the grid beside the panel, away from the
     * recipe viewer's buttons in the window's corner. The arrow row is never its place.
     *
     * @return {@code null} if no place holds it without covering a button or an arrow
     */
    @Nullable
    Stand stand(int roomLeft, int roomDown) {
        Rect2i full = StandPreview.box(0, 0, StandPreview.SCALE);
        int under = bottom(0) + STAND_GAP;
        if (under + full.getHeight() <= STAND_BOTTOM) {
            return new Stand(Math.max(STAND_X, full.getWidth() / 2 - roomLeft), STAND_Y, StandPreview.SCALE, full.getWidth());
        }
        if (!paged()) {
            int top = Math.max(y(count() - 1), STAND_BOTTOM - full.getHeight());
            Stand beside = standIn(x(count() - 1) + BUTTON_SIZE + STAND_GAP, -PANEL_GAP, top, STAND_BOTTOM);
            if (beside != null) {
                return beside;
            }
        }
        return standIn(-roomLeft, -PANEL_GAP, under, Math.max(STAND_BOTTOM, roomDown - PatternButtonGrid.VIEWER_BUTTONS));
    }

    /** The largest stand in a place, against its right and upper edge, or {@code null} if it is too small. */
    @Nullable
    private static Stand standIn(int left, int right, int top, int bottom) {
        int scale = Math.min(StandPreview.SCALE, (bottom - top) / 2);
        if (scale < STAND_MIN_SCALE || right - left < STAND_MIN_WIDTH) {
            return null;
        }
        int width = Math.min(right - left, StandPreview.box(0, 0, scale).getWidth());
        return new Stand(right - (width + 1) / 2, top + 2 * scale - StandPreview.GRAB_DROP, scale, width);
    }

    int count() {
        return tabs.size();
    }

    int pageCount() {
        return starts.size();
    }

    /** Whether the arrows show at all: upstream hides both while one page holds everything. */
    boolean paged() {
        return pageCount() > 1;
    }

    /** The page holding roster position {@code index}. */
    int pageOf(int index) {
        int page = pageCount() - 1;
        while (page > 0 && index < starts.get(page)) {
            page--;
        }
        return page;
    }

    /**
     * The page a station opens on. It opens with its first button selected, Repair, which says nothing about the
     * page the player wants, so then it is the one last looked at. Otherwise it is the selected button's.
     */
    int openingPage(int selected, int lastPage) {
        return selected == 0 ? clampPage(lastPage) : pageOf(selected);
    }

    /**
     * The page to go on with after a resize or on the way back from another screen: the selected button's if that
     * has changed since {@code before}, else the one that has the first button of {@code page} there.
     */
    int pageAfter(ToolStationSelection before, int page, int selectedBefore, int selected) {
        return pageOf(selected == selectedBefore ? before.firstIndex(page) : selected);
    }

    int clampPage(int page) {
        return Math.clamp(page, 0, pageCount() - 1);
    }

    /** First roster position on {@code page}. */
    int firstIndex(int page) {
        return starts.get(page);
    }

    /** One past the last roster position on {@code page}. */
    int endIndex(int page) {
        return page + 1 < pageCount() ? starts.get(page + 1) : count();
    }

    /** Rows the grid draws on {@code page}. */
    int rowsOn(int page) {
        return Math.ceilDiv(endIndex(page) - firstIndex(page), columns);
    }

    int width() {
        return columns * PITCH - SPACING;
    }

    /** Position of roster position {@code index}, on whichever page holds it. */
    int x(int index) {
        return -width() - PANEL_GAP + placeOnPage(index) % columns * PITCH;
    }

    int y(int index) {
        return BUTTONS_Y + placeOnPage(index) / columns * PITCH;
    }

    private int placeOnPage(int index) {
        return index - firstIndex(pageOf(index));
    }

    /** The next arrow, under the last column. The previous one is under the first. */
    int nextArrowX() {
        return -PANEL_GAP - BUTTON_SIZE;
    }

    /** The arrow row, under the last row a page can have. */
    int arrowsY() {
        return BUTTONS_Y + rows * PITCH;
    }

    /** Where the grid ends on {@code page}, the arrow row included when there is one. */
    int bottom(int page) {
        return paged() ? arrowsY() + BUTTON_SIZE : BUTTONS_Y + rowsOn(page) * PITCH - SPACING;
    }
}
