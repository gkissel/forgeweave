package dev.gkissel.forgeweave.client;

import java.util.function.BooleanSupplier;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.resources.Identifier;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * The energized tank's overdrive switch: a knob with a bolt on it that sits left while overdrive is
 * off and right, lit, while it is on. It is a vanilla button underneath, so the click sound, Tab and
 * arrow-key focus, Enter and Space, and the narrator all work as they do on any other button. The
 * screen keeps {@link #getMessage()} at "Overdrive on" or "Overdrive off", which is what gets read out.
 */
final class OverdriveSwitch extends AbstractButton {
    static final int WIDTH = 30;
    static final int HEIGHT = 17;

    private static final Identifier TRACK_OFF = sprite("switch_off");
    private static final Identifier TRACK_ON = sprite("switch_on");
    private static final Identifier KNOB = sprite("knob");
    private static final Identifier KNOB_HIGHLIGHTED = sprite("knob_highlighted");
    private static final Identifier KNOB_DISABLED = sprite("knob_disabled");
    private static final Identifier BOLT_OFF = sprite("bolt_off");
    private static final Identifier BOLT_ON = sprite("bolt_on");

    private static final int KNOB_SIZE = 15;
    private static final int KNOB_ON_X = 14;
    private static final int KNOB_OFF_X = 1;
    private static final int KNOB_Y = 1;
    private static final int BOLT_X = 5;
    private static final int BOLT_Y = 4;
    private static final int BOLT_WIDTH = 5;
    private static final int BOLT_HEIGHT = 7;

    private final BooleanSupplier on;
    private final Runnable press;

    OverdriveSwitch(int x, int y, BooleanSupplier on, Runnable press) {
        super(x, y, WIDTH, HEIGHT, CommonComponents.EMPTY);
        this.on = on;
        this.press = press;
    }

    /** Asks only. The knob moves when the tank's own flag comes back changed. */
    @Override
    public void onPress(InputWithModifiers input) {
        press.run();
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        boolean right = on.getAsBoolean();
        boolean lit = right && active;
        int knobX = getX() + (right ? KNOB_ON_X : KNOB_OFF_X);
        int knobY = getY() + KNOB_Y;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, lit ? TRACK_ON : TRACK_OFF, getX(), getY(), WIDTH, HEIGHT);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, !active ? KNOB_DISABLED : isHoveredOrFocused() ? KNOB_HIGHLIGHTED : KNOB,
                knobX, knobY, KNOB_SIZE, KNOB_SIZE);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, lit ? BOLT_ON : BOLT_OFF, knobX + BOLT_X, knobY + BOLT_Y, BOLT_WIDTH, BOLT_HEIGHT);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }

    private static Identifier sprite(String name) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, "energized_tank/" + name);
    }
}
