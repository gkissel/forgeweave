package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;


import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.caster.BlockSides;
import dev.gkissel.forgeweave.caster.BlockSides.Face;
import dev.gkissel.forgeweave.caster.SideMode;
import dev.gkissel.forgeweave.caster.SidesView;

/**
 * The panel for a block's {@link BlockSides}, next to the block's own screen: a gear button, and once
 * that is clicked the two switches and the six faces of the block unfolded, its front in the middle. A
 * ring in each face's colour says what the face lets through.
 *
 * <p>Works for any screen that can hand it a {@link SidesView} and send a button id. That screen has to
 * place it, draw it last, offer it clicks first and leave everything under it alone while it
 * {@link #covers} the mouse. Where the window is too narrow for the open panel it lies on top of the
 * screen's left edge.
 *
 * <p>The sheet is original art from {@code scripts/generate_seared_caster_textures.py}.
 */
final class SideSettingsPanel {
    private static final Identifier SHEET =
            Identifier.fromNamespaceAndPath(Forgeweave.MODID, "textures/gui/side_settings.png");
    private static final int SHEET_SIZE = 128;
    private static final int WIDTH = 94;
    private static final int HEIGHT = 82;
    private static final int TAB = 24;
    private static final int HEADER = 18;
    private static final int TITLE_X = 20;
    private static final int TITLE_Y = 7;

    private static final int SWITCH_X = 10;
    private static final int PULL_Y = 27;
    private static final int PUSH_Y = 47;
    private static final int CUBE_X = 31;
    private static final int CUBE_Y = 20;
    private static final int STEP = 19;
    private static final int SQUARE = 16;
    private static final int PIECES_V = 82;

    private static final int TEXT_COLOR = 0xFF404040;
    private static final int HOVERED = 0xFFFFFFFF;
    private static final String KEY = "gui.forgeweave.sides.";

    private final Supplier<SidesView> view;
    private final IntConsumer press;
    private boolean open;
    private int right;
    private int top;

    /** @param press sends one of {@link BlockSides}' button ids */
    SideSettingsPanel(Supplier<SidesView> view, IntConsumer press) {
        this.view = view;
        this.press = press;
    }

    /** Puts the panel's right edge at {@code right}, on the screen. Opening it makes it grow to the left. */
    void place(int right, int top) {
        this.right = right;
        this.top = top;
    }

    /** What it takes up right now. */
    Rect2i area() {
        return new Rect2i(left(), top, open ? WIDTH : TAB, open ? HEIGHT : TAB);
    }

    boolean covers(double mouseX, double mouseY) {
        return area().contains((int) mouseX, (int) mouseY);
    }

    private int left() {
        return Math.max(0, right - (open ? WIDTH : TAB));
    }

    // ------------------------------------------------------------------ drawing

    void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.nextStratum(); // above the slots and their counts; the stack the player carries comes after
        if (open) {
            renderOpen(graphics, mouseX, mouseY);
        } else {
            blit(graphics, left(), top, WIDTH, 0, TAB, TAB);
        }
    }

    private void renderOpen(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        SidesView sides = view.get();
        blit(graphics, left(), top, 0, 0, WIDTH, HEIGHT);
        graphics.text(Minecraft.getInstance().font, translate("title"), left() + TITLE_X, top + TITLE_Y, TEXT_COLOR, false);
        blit(graphics, left() + SWITCH_X, top + PULL_Y, sides.pull() ? 64 : 48, PIECES_V, SQUARE, SQUARE);
        blit(graphics, left() + SWITCH_X, top + PUSH_Y, sides.push() ? 96 : 80, PIECES_V, SQUARE, SQUARE);
        Face hovered = faceAt(mouseX, mouseY);
        for (Face face : Face.values()) {
            int x = x(face);
            int y = y(face);
            if (sides.isInside(face)) {
                blit(graphics, x, y, 16, PIECES_V, SQUARE, SQUARE);
                continue;
            }
            int ring = ring(sides.mode(face));
            blit(graphics, x, y, face == Face.FRONT ? 32 : 0, PIECES_V, SQUARE, SQUARE);
            if (face == Face.FRONT) {
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, front(sides.block()), x + 2, y + 2, 12, 12);
                graphics.outline(x + 2, y + 2, 12, 12, ring);
            } else {
                graphics.outline(x + 4, y + 4, 8, 8, ring);
                graphics.outline(x + 5, y + 5, 6, 6, ring);
            }
            if (face == hovered) {
                graphics.outline(x, y, SQUARE, SQUARE, HOVERED);
            }
        }
    }

    private static int ring(SideMode mode) {
        return switch (mode) {
            case OFF -> 0xFF555555;
            case INPUT -> 0xFF4696FF;
            case OUTPUT -> 0xFFFF9628;
            case IN_AND_OUT -> 0xFFBE64FF;
        };
    }

    /** Whatever the block shows on its front right now, tier and all. */
    private static TextureAtlasSprite front(BlockState block) {
        List<TextureAtlasSprite> layers = frontLayers(block);
        return layers.isEmpty() ? Minecraft.getInstance().getModelManager().getBlockStateModelSet().getParticleMaterial(block).sprite()
                : layers.getFirst();
    }

    /** The textures on the front of {@code block}, the outermost first. An Alloy Caster has two. */
    static List<TextureAtlasSprite> frontLayers(BlockState block) {
        if (!block.hasProperty(HorizontalDirectionalBlock.FACING)) {
            return List.of();
        }
        List<BlockStateModelPart> parts = new ArrayList<>();
        Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(block)
                .collectParts(BlockAndTintGetter.EMPTY, BlockPos.ZERO, block, RandomSource.create(0), parts);
        return parts.stream().flatMap(part -> part.getQuads(block.getValue(HorizontalDirectionalBlock.FACING)).stream())
                .map(quad -> quad.materialInfo().sprite()).toList();
    }

    private static void blit(GuiGraphicsExtractor graphics, int x, int y, int u, int v, int width, int height) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, SHEET, x, y, u, v, width, height, SHEET_SIZE, SHEET_SIZE);
    }

    // ------------------------------------------------------------------ the mouse

    private int x(Face face) {
        return left() + CUBE_X + STEP * switch (face) {
            case LEFT -> 0;
            case TOP, FRONT, BOTTOM -> 1;
            case RIGHT, BACK -> 2;
        };
    }

    private int y(Face face) {
        return top + CUBE_Y + STEP * switch (face) {
            case TOP -> 0;
            case LEFT, FRONT, RIGHT -> 1;
            case BOTTOM, BACK -> 2;
        };
    }

    private static boolean onSquare(int x, int y, double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + SQUARE && mouseY >= y && mouseY < y + SQUARE;
    }

    @Nullable
    private Face faceAt(double mouseX, double mouseY) {
        for (Face face : Face.values()) {
            if (open && onSquare(x(face), y(face), mouseX, mouseY)) {
                return face;
            }
        }
        return null;
    }

    /** {@link BlockSides#PULL_BUTTON}, {@link BlockSides#PUSH_BUTTON} or -1. */
    private int switchAt(double mouseX, double mouseY) {
        if (!open) {
            return -1;
        }
        return onSquare(left() + SWITCH_X, top + PULL_Y, mouseX, mouseY) ? BlockSides.PULL_BUTTON
                : onSquare(left() + SWITCH_X, top + PUSH_Y, mouseX, mouseY) ? BlockSides.PUSH_BUTTON : -1;
    }

    private boolean onGear(double mouseX, double mouseY) {
        return covers(mouseX, mouseY) && (!open || mouseY < top + HEADER);
    }

    /** Returns whether the click was on the panel, which is all the screen may do with it. */
    boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!covers(mouseX, mouseY)) {
            return false;
        }
        Face face = faceAt(mouseX, mouseY);
        int toggled = switchAt(mouseX, mouseY);
        if (button > 1) {
            return true;
        }
        if (onGear(mouseX, mouseY)) {
            open = !open;
        } else if (toggled >= 0) {
            press.accept(toggled);
        } else if (face != null && !view.get().isInside(face)) {
            press.accept(face.ordinal() + (button == 1 ? BlockSides.PREVIOUS_BUTTON : 0));
        } else {
            return true;
        }
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        return true;
    }

    List<Component> tooltip(double mouseX, double mouseY) {
        SidesView sides = view.get();
        Face face = faceAt(mouseX, mouseY);
        int toggled = switchAt(mouseX, mouseY);
        if (face != null) {
            return faceTooltip(sides, face);
        }
        if (toggled >= 0) {
            boolean pull = toggled == BlockSides.PULL_BUTTON;
            String key = pull ? "pull" : "push";
            return List.of(translate(key, translate((pull ? sides.pull() : sides.push()) ? "on" : "off")),
                    translate(key + ".hint").withStyle(ChatFormatting.GRAY), change());
        }
        return onGear(mouseX, mouseY) ? List.of(translate("title")) : List.of();
    }

    private static List<Component> faceTooltip(SidesView sides, Face face) {
        Component name = translate("face." + face.getSerializedName());
        if (sides.isInside(face)) {
            return List.of(name, translate("inside").withStyle(ChatFormatting.GRAY));
        }
        List<Component> tooltip = new ArrayList<>();
        tooltip.add(translate("face", name, translate("mode." + sides.mode(face).getSerializedName())));
        if (!sides.neighbour(face).getString().isEmpty()) {
            tooltip.add(translate("next_to", sides.neighbour(face)).withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(change());
        return tooltip;
    }

    private static Component change() {
        return translate("change").withStyle(ChatFormatting.YELLOW);
    }

    private static MutableComponent translate(String key, Object... args) {
        return Component.translatable(KEY + key, args);
    }
}
