package dev.gkissel.forgeweave.jei;

import java.util.List;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.caster.Alloy;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * How a {@link CasterDisplay} looks, in JEI and in EMI alike: where its slots are, everything drawn
 * around them, and the four core buttons of an ore. Imports neither viewer, like
 * {@link JeiCategoryGeometry} and for the same reason.
 */
public final class CasterPage {
    public static final int WIDTH = 152;
    public static final int HEIGHT = 66;
    private static final int INPUT_X = 13;
    /** Where an Alloy Caster's three inputs start, side by side. */
    private static final int ALLOY_INPUT_X = 1;
    private static final int SLOT = 18;
    public static final int OUTPUT_X = 105;
    public static final int CAST_X = 135;
    public static final int SLOT_Y = 5;
    /** The byproduct's own slot, under the result. */
    public static final int BYPRODUCT_X = 105;
    public static final int BYPRODUCT_Y = 28;
    private static final int FLUID_X = 1;
    private static final int FLUID_STEP = 62;
    /** Three fluids stand closer, and from this many mB on they have no room for the unit. */
    private static final int THREE_FLUIDS_STEP = 50;
    private static final int LONG_AMOUNT = 1000;
    public static final int FLUID_Y = 31;
    public static final int FLUID_SIZE = 7;

    private static final int BIG_SLOT = 26;
    private static final int FLAME_X = 43;
    /** How much further right the flame and the arrow are beside three inputs. */
    private static final int ALLOY_FLAME_SHIFT = 14;
    private static final int ALLOY_ARROW_SHIFT = 7;
    private static final int FLAME_Y = 6;
    private static final int ARROW_X = 67;
    private static final int ARROW_Y = 5;
    private static final int ARROW_WIDTH = 24;
    private static final int ARROW_HEIGHT = 17;
    private static final int ARROW_MILLIS = 5000;
    private static final int BUTTON_Y = 46;
    private static final int BUTTON_SIZE = 19;
    private static final int BUTTON_STEP = 20;
    private static final int NOTE_Y = 53;

    private static final int TEXT = 0xFF404040;
    private static final int NOTE = 0xFF6E6E6E;
    private static final int LIGHT = 0xFFFFFFFF;
    private static final int SHADE = 0xFF373737;
    private static final int WELL = 0xFF8B8B8B;
    private static final int OUTLINE = 0xFF000000;
    private static final int BUTTON = 0xFF6F6F6F;
    private static final int BUTTON_CHOSEN = 0xFF526E94;

    private static final Identifier SHEET =
            Identifier.fromNamespaceAndPath(Forgeweave.MODID, "textures/gui/seared_caster.png");
    private static final int SHEET_SIZE = 256;
    private static final Identifier BASIN =
            Identifier.fromNamespaceAndPath(Forgeweave.MODID, "textures/derived/block/casting_basin_side.png");
    private static final String KEY = "jei.category.forgeweave.seared_caster.";

    /** The core the player last clicked. One choice for every page, because a player has one smeltery at a time. */
    private static SmelteryCore core = SmelteryCore.STANDARD;

    private CasterPage() {}

    /** The left edge of what is in input slot {@code index}. */
    public static int inputX(CasterDisplay display, int index) {
        return display.alloy() == null ? INPUT_X : ALLOY_INPUT_X + index * SLOT;
    }

    /** The left edge of the little square with input {@code index}'s fluid. */
    public static int fluidX(CasterDisplay display, int index) {
        return FLUID_X + index * (display.inputSlots() > 2 ? THREE_FLUIDS_STEP : FLUID_STEP);
    }

    public static CasterDisplay.Counts counts(CasterDisplay display) {
        return display.counts(core);
    }

    /** Remembers the core whose button is under the mouse. Returns whether that changed anything. */
    public static boolean click(CasterDisplay display, double mouseX, double mouseY) {
        SmelteryCore clicked = coreAt(display, mouseX, mouseY);
        if (clicked == null || clicked == core) {
            return false;
        }
        core = clicked;
        return true;
    }

    private static SmelteryCore coreAt(CasterDisplay display, double mouseX, double mouseY) {
        if (!display.scalesWithCore() || mouseY < BUTTON_Y || mouseY >= BUTTON_Y + BUTTON_SIZE || mouseX < 0) {
            return null;
        }
        int index = (int) mouseX / BUTTON_STEP;
        return index < SmelteryCore.values().length && mouseX - index * BUTTON_STEP < BUTTON_SIZE
                ? SmelteryCore.values()[index] : null;
    }

    /** The name of the core or the basin under the mouse, or nothing. The slots bring their own tooltips. */
    public static List<Component> tooltip(CasterDisplay display, double mouseX, double mouseY) {
        SmelteryCore hovered = coreAt(display, mouseX, mouseY);
        if (hovered != null) {
            return List.of(item(hovered).getHoverName());
        }
        boolean onBasin = display.usesBasin() && mouseX >= CAST_X && mouseX < CAST_X + 16 && mouseY >= SLOT_Y && mouseY < SLOT_Y + 16;
        return onBasin ? List.of(Component.translatable(KEY + "built_in_basin")) : List.of();
    }

    /** Everything but the ingredients. */
    public static void draw(GuiGraphicsExtractor graphics, CasterDisplay display) {
        var font = Minecraft.getInstance().font;
        CasterDisplay.Counts counts = counts(display);
        boolean alloy = display.alloy() != null;
        for (int slot = 0; slot < (alloy ? Alloy.TANKS : 1); slot++) {
            well(graphics, inputX(display, slot) - 1, SLOT_Y - 1, SLOT, SLOT);
        }
        well(graphics, OUTPUT_X - 5, SLOT_Y - 5, BIG_SLOT, BIG_SLOT);
        well(graphics, CAST_X - 1, SLOT_Y - 1, 18, 18);
        if (counts.outputs().size() > 1) {
            well(graphics, BYPRODUCT_X - 1, BYPRODUCT_Y - 1, 18, 18);
        }
        if (display.usesBasin()) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, BASIN, CAST_X, SLOT_Y, 0, 0, 16, 16, 16, 16);
        }
        int arrowX = ARROW_X + (alloy ? ALLOY_ARROW_SHIFT : 0);
        graphics.blit(RenderPipelines.GUI_TEXTURED, SHEET, FLAME_X + (alloy ? ALLOY_FLAME_SHIFT : 0), FLAME_Y, 216, 94, 14, 14, SHEET_SIZE, SHEET_SIZE);
        graphics.blit(RenderPipelines.GUI_TEXTURED, SHEET, arrowX, ARROW_Y, 192, 80, ARROW_WIDTH, ARROW_HEIGHT, SHEET_SIZE, SHEET_SIZE);
        graphics.blit(RenderPipelines.GUI_TEXTURED, SHEET, arrowX, ARROW_Y, 192, 97, (int) (Util.getMillis() % ARROW_MILLIS * ARROW_WIDTH / ARROW_MILLIS),
                ARROW_HEIGHT, SHEET_SIZE, SHEET_SIZE);

        boolean bare = display.inputSlots() > 2 && counts.fluidAmounts().stream().anyMatch(amount -> amount >= LONG_AMOUNT);
        for (int index = 0; index < display.inputSlots(); index++) {
            int amount = counts.fluidAmounts().get(index);
            int x = fluidX(display, index);
            graphics.fill(x - 1, FLUID_Y - 1, x + FLUID_SIZE + 1, FLUID_Y + FLUID_SIZE + 1, SHADE);
            graphics.text(font, bare ? Component.literal(Integer.toString(amount)) : Component.translatable(KEY + "fluid", amount),
                    x + FLUID_SIZE + 4, FLUID_Y, TEXT, false);
        }

        if (display.scalesWithCore()) {
            for (SmelteryCore each : SmelteryCore.values()) {
                int x = each.ordinal() * BUTTON_STEP;
                graphics.fill(x, BUTTON_Y, x + BUTTON_SIZE, BUTTON_Y + BUTTON_SIZE, each == core ? LIGHT : OUTLINE);
                graphics.fill(x + 1, BUTTON_Y + 1, x + BUTTON_SIZE - 1, BUTTON_Y + BUTTON_SIZE - 1,
                        each == core ? BUTTON_CHOSEN : BUTTON);
                graphics.item(item(each), x + 2, BUTTON_Y + 2);
            }
            graphics.text(font, Component.translatable(KEY + "multiplier", display.multiplier(core)),
                    SmelteryCore.values().length * BUTTON_STEP + 4, NOTE_Y, TEXT, false);
        } else {
            graphics.text(font, Component.translatable(KEY + (display.usesBasin() ? "built_in_basin" : "built_in_cast")),
                    0, NOTE_Y, NOTE, false);
        }
    }

    private static void well(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, LIGHT);
        graphics.fill(x, y, x + width - 1, y + height - 1, SHADE);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, WELL);
    }

    private static ItemStack item(SmelteryCore core) {
        return new ItemStack(switch (core) {
            case STANDARD -> ForgeweaveItems.STANDARD_CORE.get();
            case NETHER -> ForgeweaveItems.NETHER_CORE.get();
            case END -> ForgeweaveItems.END_CORE.get();
            case DEEP -> ForgeweaveItems.DEEP_CORE.get();
        });
    }
}
