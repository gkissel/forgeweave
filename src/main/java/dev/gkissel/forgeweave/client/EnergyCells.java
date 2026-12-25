package dev.gkissel.forgeweave.client;

import java.util.Locale;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * A Forge Energy buffer drawn as a column of {@value #CELLS} cells that light from the bottom up:
 * red, or blue while the machine runs in overdrive. For any screen with a buffer to show.
 */
public final class EnergyCells {
    static final int WIDTH = 18;
    static final int HEIGHT = 54;
    static final int CELLS = 9;

    private static final Identifier COLUMN = sprite("energy_cells");
    private static final Identifier EMPTY = sprite("energy_cell_empty");
    private static final Identifier LIT = sprite("energy_cell");
    private static final Identifier LIT_OVERDRIVE = sprite("energy_cell_overdrive");

    private static final int CELL_X = 2;
    private static final int CELL_WIDTH = WIDTH - CELL_X * 2;
    private static final int INNER_HEIGHT = HEIGHT - 2;

    /**
     * How many cells {@code stored} lights, to the nearest one. A buffer the machine can still run on
     * ({@code usable}) always lights at least one, so the column is never dark over a working machine.
     */
    static int lit(int stored, int capacity, boolean usable) {
        if (capacity <= 0 || stored <= 0) {
            return 0;
        }
        int nearest = (int) Math.round((double) Math.min(stored, capacity) * CELLS / capacity);
        return usable ? Math.max(1, nearest) : nearest;
    }

    static void render(GuiGraphicsExtractor graphics, int x, int y, int lit, boolean overdrive) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, COLUMN, x, y, WIDTH, HEIGHT);
        for (int i = 0; i < CELLS; i++) {
            // 52 pixels do not split into nine, so a cell is four or five tall over a one-pixel gap.
            int from = i * INNER_HEIGHT / CELLS;
            int to = (i + 1) * INNER_HEIGHT / CELLS;
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, i >= lit ? EMPTY : overdrive ? LIT_OVERDRIVE : LIT,
                    x + CELL_X, y + HEIGHT - to, CELL_WIDTH, to - from - 1);
        }
    }

    /** The exact charge out of the capacity, for the column's hover. */
    static Component tooltip(int stored, int capacity) {
        return Component.translatable("gui.forgeweave.energized_tank.energy", exact(stored), exact(capacity));
    }

    public static String exact(int amount) {
        return String.format(Locale.ROOT, "%,d", amount);
    }

    /** {@code amount} to one decimal with a k, M or G, for a number too long to print in full. */
    static String shortened(int amount) {
        return amount >= 1_000_000_000 ? shortened(amount, 1_000_000_000, 'G')
                : amount >= 1_000_000 ? shortened(amount, 1_000_000, 'M')
                : amount >= 1_000 ? shortened(amount, 1_000, 'k')
                : Integer.toString(amount);
    }

    /** Rounds down, so a buffer or a price never reads as more than it is by a whole unit. */
    private static String shortened(int amount, int unit, char suffix) {
        return String.format(Locale.ROOT, "%d.%d%c", amount / unit, amount % unit / (unit / 10), suffix);
    }

    private static Identifier sprite(String name) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, "station/" + name);
    }

    private EnergyCells() {}
}
