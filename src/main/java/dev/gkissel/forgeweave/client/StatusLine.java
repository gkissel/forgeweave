package dev.gkissel.forgeweave.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * The dark strip a machine screen says what it is doing on: one line of text whose colour tells good
 * news from bad. The strip is nine-sliced, so any width works. A line too long for it is cut with an
 * ellipsis, and {@link #isCut} tells the screen to offer the whole text on hover.
 */
final class StatusLine {
    static final int HEIGHT = 13;

    private static final Identifier SPRITE =
            Identifier.fromNamespaceAndPath(Forgeweave.MODID, "station/status_line");
    private static final int TEXT_X = 4;
    private static final int TEXT_Y = 3;

    enum Tone {
        GOOD(0xFF6EFF6E), QUIET(0xFFAAAAAA), NOTICE(0xFFFFD860), BAD(0xFFFF6E6E);

        private final int color;

        Tone(int color) {
            this.color = color;
        }
    }

    static void render(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, Component text, Tone tone) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SPRITE, x, y, width, HEIGHT);
        graphics.text(font, PlannerWidgets.fit(font, text, width - TEXT_X * 2), x + TEXT_X, y + TEXT_Y,
                tone.color, false);
    }

    static boolean isCut(Font font, int width, Component text) {
        return font.width(text) > width - TEXT_X * 2;
    }

    private StatusLine() {}
}
