package dev.gkissel.forgeweave.client;

/**
 * The pattern buttons to the left of the Stencil Table and the Part Builder, in GUI pixels from the
 * panel's top-left corner. Plain integers, so {@code PatternButtonGridTest} can check that every
 * button is on screen without a client.
 *
 * <p>Upstream's {@code GuiStencilTable.Column_Count} is 4 with 4px gaps. With 37 patterns that takes
 * ten rows, and the last one falls below a 240px window, so the grid is 5 columns wide. A window too
 * small for that gets narrower gaps, and then 4 columns.
 */
record PatternButtonGrid(int count, int columns, int spacing) {
    static final int BUTTON_SIZE = 18;
    private static final int SPACING = 4;
    private static final int COLUMNS = 5;
    /** What the 72px beside the panel holds in a 320px window, the narrowest vanilla scales to. */
    private static final int NARROW_COLUMNS = 4;
    /** The strip at the bottom of the window where JEI and EMI draw their own corner buttons. */
    static final int VIEWER_BUTTONS = 27;

    /**
     * The grid for {@code count} buttons with {@code roomLeft} pixels beside the panel and {@code
     * roomDown} between the panel's top and the bottom of the window: the widest gaps that stay
     * clear of {@link #VIEWER_BUTTONS}. If no gap does, the grid runs into that strip without gaps.
     */
    static PatternButtonGrid fit(int count, int roomLeft, int roomDown) {
        int columns = COLUMNS * BUTTON_SIZE <= roomLeft ? COLUMNS : NARROW_COLUMNS;
        for (int spacing = SPACING; spacing > 0; spacing--) {
            PatternButtonGrid grid = new PatternButtonGrid(count, columns, spacing);
            if (grid.width() <= roomLeft && grid.height() <= roomDown - VIEWER_BUTTONS) {
                return grid;
            }
        }
        return new PatternButtonGrid(count, columns, 0);
    }

    int width() {
        return span(Math.clamp(count, 1, columns));
    }

    int height() {
        return span(Math.max(1, (count + columns - 1) / columns));
    }

    private int span(int buttons) {
        return buttons * (BUTTON_SIZE + spacing) - spacing;
    }

    /** Flush against the panel's left edge, as upstream's is (issue #79). */
    int x(int index) {
        return -width() + index % columns * (BUTTON_SIZE + spacing);
    }

    int y(int index) {
        return index / columns * (BUTTON_SIZE + spacing);
    }
}
