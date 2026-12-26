package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.navigation.ScreenDirection;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.caster.CastTarget;
import dev.gkissel.forgeweave.menu.CasterMenu;

/**
 * Every cast a Caster has, in a window that covers the player's inventory while it is open. Picking one
 * closes it. It shows {@value #COLUMNS} by {@value #ROWS} casts and scrolls when there are more.
 *
 * <p>The screen draws no slots under it and lets none of them react, see {@link CasterScreen#isHovering}.
 * The sheet is original art from {@code scripts/generate_seared_caster_textures.py}.
 */
final class CastWindow {
    static final Identifier SHEET =
            Identifier.fromNamespaceAndPath(Forgeweave.MODID, "textures/gui/caster_casts.png");
    private static final int COLUMNS = 9;
    private static final int ROWS = 5;
    private static final int CELL = 18;
    private static final int ROW_STEP = 17;

    private static final int Y = 98;
    private static final int HEIGHT = 105;
    private static final int CELLS_X = 7;
    private static final int CELLS_Y = Y + 14;
    static final int TITLE_X = 8;
    static final int TITLE_Y = Y + 5;
    private static final int BAR_X = 170;
    private static final int BAR_WIDTH = 2;
    private static final int BAR_HEIGHT = (ROWS - 1) * ROW_STEP + CELL;

    private static final int FRAME_COLOR = 0xFFFFD860;
    private static final int HOVER_COLOR = 0x6EFFFFFF;
    private static final int BAR_COLOR = 0xFF373737;

    private final CasterScreen<?> screen;
    private final List<Cell> cells = new ArrayList<>();
    /** The list the cells were filled from. */
    private List<CastTarget> casts = List.of();
    /** The first line in sight. */
    private int scroll;
    private boolean open;
    private int left;
    private int top;

    CastWindow(CasterScreen<?> screen) {
        this.screen = screen;
    }

    /** Makes the buttons for a Caster's panel with its corner at {@code left} and {@code top}. */
    List<Cell> init(int left, int top) {
        this.left = left;
        this.top = top;
        cells.clear();
        for (int index = 0; index < COLUMNS * ROWS; index++) {
            cells.add(new Cell(index));
        }
        fill();
        return cells;
    }

    boolean isOpen() {
        return open;
    }

    void setOpen(boolean open) {
        this.open = open;
        casts = screen.getMenu().casts();
        int selected = casts.indexOf(screen.view().selected()) / COLUMNS;
        scroll = Math.clamp(scroll, selected - ROWS + 1, Math.max(0, selected));
        fill();
    }

    /** The cell with the selected cast, or {@code null} while it isn't in sight. */
    @Nullable
    Cell selectedCell() {
        return cells.stream().filter(cell -> cell.isVisible() && cell.cast.equals(screen.view().selected())).findFirst().orElse(null);
    }

    boolean covers(double mouseX, double mouseY) {
        return open && mouseX >= left && mouseX < left + CasterMenu.PANEL_WIDTH
                && mouseY >= top + Y && mouseY < top + Y + HEIGHT;
    }

    private int lastScroll() {
        return Math.max(0, Mth.positiveCeilDiv(casts.size(), COLUMNS) - ROWS);
    }

    /** Hands each cell its cast. Only when something changes, not every frame. */
    private void fill() {
        scroll = Math.clamp(scroll, 0, lastScroll());
        for (Cell cell : cells) {
            int index = scroll * COLUMNS + cell.index;
            cell.show(open && index < casts.size() ? casts.get(index) : null);
        }
    }

    /** Returns whether there was anywhere to scroll to. */
    boolean scrollBy(int lines) {
        int before = scroll;
        scroll += lines;
        fill();
        return scroll != before;
    }

    /** Esc closes it, and the arrow keys scroll it past its first and last line. */
    boolean keyPressed(KeyEvent event) {
        if (!open) {
            return false;
        }
        if (event.isEscape()) {
            screen.openCasts(false);
            return true;
        }
        int step = event.isUp() ? -1 : event.isDown() ? 1 : 0;
        if (step == 0 || !(screen.getFocused() instanceof Cell cell)
                || cell.index / COLUMNS != (step < 0 ? 0 : ROWS - 1) || !scrollBy(step)) {
            return false;
        }
        if (!cell.isVisible()) { // the last line can be short
            screen.setFocused(cells.stream().filter(Cell::isVisible).reduce((one, other) -> other).orElse(null));
        }
        screen.triggerImmediateNarration(true);
        return true;
    }

    /** Everything under the casts. */
    void renderBack(GuiGraphicsExtractor graphics) {
        if (!open) {
            return;
        }
        if (casts != screen.getMenu().casts()) { // a reload on the server
            casts = screen.getMenu().casts();
            fill();
        }
        graphics.blit(GuiPipeline.TEXTURED, SHEET, left, top + Y, 0, 0, CasterMenu.PANEL_WIDTH, HEIGHT,
                CasterScreen.SHEET_SIZE, CasterScreen.SHEET_SIZE);
        if (lastScroll() > 0) {
            int thumb = Math.max(8, BAR_HEIGHT * ROWS / (ROWS + lastScroll()));
            int y = top + CELLS_Y + (BAR_HEIGHT - thumb) * scroll / lastScroll();
            graphics.fill(left + BAR_X, y, left + BAR_X + BAR_WIDTH, y + thumb, BAR_COLOR);
        }
    }

    /** The gold frame of the selected cast, over a slot with its corner at {@code x} and {@code y}. */
    static void renderFrame(GuiGraphicsExtractor graphics, int x, int y) {
        graphics.outline(x, y, CELL, CELL, FRAME_COLOR);
        graphics.outline(x + 1, y + 1, CELL - 2, CELL - 2, FRAME_COLOR);
    }

    /** One place in the window, which shows another cast after scrolling. */
    final class Cell extends AbstractButton {
        private final int index;
        private CastTarget cast = CastTarget.DEFAULT;

        private Cell(int index) {
            super(left + CELLS_X + index % COLUMNS * CELL, top + CELLS_Y + index / COLUMNS * ROW_STEP, CELL, CELL, Component.empty());
            this.index = index;
        }

        private void show(@Nullable CastTarget cast) {
            visible = cast != null;
            active = visible;
            if (cast != null) {
                this.cast = cast;
                setMessage(cast.name());
                setTooltip(Tooltip.create(cast.name(), null));
            }
        }

        @Override
        public void onPress(InputWithModifiers input) {
            screen.selectCast(cast);
        }

        /** The lines overlap by a pixel, and the border Minecraft starts from lies past the next line's top. */
        @Override
        public ScreenRectangle getBorderForArrowNavigation(ScreenDirection direction) {
            return getRectangle();
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics) {
            int mouseX = graphics.mouseX();
            int mouseY = graphics.mouseY();
            isHovered &= !screen.isCovered(mouseX, mouseY);
            CasterScreen.renderCast(graphics, cast, getX() + 1, getY() + 1);
            if (cast.equals(screen.view().selected())) {
                renderFrame(graphics, getX(), getY());
            }
            if (CasterScreen.isLit(this)) {
                graphics.fill(getX() + 1, getY() + 1, getX() + 17, getY() + 17, HOVER_COLOR);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
