package dev.gkissel.forgeweave.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

import dev.gkissel.forgeweave.caster.CastTarget;

/**
 * The selected cast on a Caster's screen, with its name and an arrow. All of it is one button, which opens
 * and closes the {@link CastWindow}. An order that casts with something else doesn't change what it shows.
 */
final class CastRow extends AbstractButton {
    private static final int X = 7;
    private static final int Y = 76;
    private static final int WIDTH = 162;
    private static final int HEIGHT = 18;
    private static final int SHEET_Y = 105;
    private static final int ARROW_X = 144;
    private static final int NAME_X = 26;
    private static final int NAME_Y = 5;
    private static final int NAME_WIDTH = 114;
    private static final int NAME_COLOR = 0xFFFFD860;
    private static final int HOVER_COLOR = 0xFFFFFFA0;

    private final CasterScreen<?> screen;
    private CastTarget cast = CastTarget.DEFAULT;

    CastRow(CasterScreen<?> screen, int left, int top) {
        super(left + X, top + Y, WIDTH, HEIGHT, Component.empty());
        this.screen = screen;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        screen.openCasts(!screen.choosesCast());
    }

    private void show(CastTarget cast) {
        this.cast = cast;
        Component hint = CasterScreen.hint("selected_cast.hint").append("\n").append(CasterScreen.hint("change_cast"));
        setMessage(CasterScreen.translate("selected_cast", cast.name()));
        setTooltip(Tooltip.create(Component.empty().append(cast.name().copy().withStyle(ChatFormatting.WHITE)).append("\n").append(hint), hint));
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        isHovered &= !screen.isCovered(mouseX, mouseY);
        if (!cast.equals(screen.view().selected())) {
            show(screen.view().selected());
        }
        graphics.blit(GuiPipeline.TEXTURED, CastWindow.SHEET, getX(), getY(), 0, SHEET_Y, WIDTH, HEIGHT, CasterScreen.SHEET_SIZE, CasterScreen.SHEET_SIZE);
        if (screen.choosesCast()) {
            graphics.blit(GuiPipeline.TEXTURED, CastWindow.SHEET, getX() + ARROW_X, getY(), WIDTH, SHEET_Y, HEIGHT, HEIGHT,
                    CasterScreen.SHEET_SIZE, CasterScreen.SHEET_SIZE);
        }
        if (cast.isFixed()) { // it isn't until the server has sent the first view
            CasterScreen.renderCast(graphics, cast, getX() + 1, getY() + 1);
            graphics.text(screen.font(), screen.shorten(cast.name(), NAME_WIDTH), getX() + NAME_X, getY() + NAME_Y,
                    CasterScreen.isLit(this) ? HOVER_COLOR : NAME_COLOR, false);
        }
        CastWindow.renderFrame(graphics, getX(), getY());
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
