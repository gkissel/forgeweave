package dev.gkissel.forgeweave.client;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import javax.annotation.Nullable;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.navigation.CommonInputs;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * The planner's controls drawn with the stations' own art (issue #1257): the Tool Station's side
 * button stretched to a text button, the info panel's frame around text fields and lists, and
 * {@link StationScreen}'s tabs. All of them are vanilla widgets, so focus, Tab and arrow keys,
 * narration and tooltips come from vanilla.
 */
final class PlannerWidgets {
    /** Dark on the wood and metal buttons and on the grey panel; light on the info panel's near-black. */
    static final int DARK_TEXT = 0xFF1C140A;
    static final int PANEL_TEXT = 0xFF303030;
    static final int LIGHT_TEXT = 0xFFF0F0F0;
    static final int HINT_TEXT = 0xFFA0A0A0;
    private static final int DISABLED_TEXT = 0xFF5A4A34;
    private static final int FOCUS_OUTLINE = 0xFFFFFFFF;
    private static final int SELECTED_FILL = 0x60FFFFFF;
    private static final int HOVER_FILL = 0x30FFFFFF;

    private static final ResourceLocation BLANK =
            ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "textures/derived/gui/blank.png");
    private static final ResourceLocation GENERIC =
            ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "textures/derived/gui/generic.png");
    private static final int SHEET = 256;
    private static final int GENERIC_SHEET = 64;
    private static final int PANEL_BORDER = 7;
    /** How much of {@code blank.png}'s panel lies above its inventory slots, i.e. is plain. */
    private static final int PANEL_PLAIN_H = 70;
    private static final int PANEL_SHEET_H = 166;
    private static final int SLOT_UV = 7;
    private static final int BUTTON_SPRITE = 18;
    private static final int BUTTON_BORDER = 3;
    private static final int ICON_W = 18;

    private PlannerWidgets() {}

    // ------------------------------------------------------------------ drawing

    /** The plain station panel, {@code blank.png}, at any height: its edges and its empty upper part. */
    static void panel(GuiGraphics graphics, ScreenRectangle area) {
        int b = PANEL_BORDER;
        int topH = b + PANEL_PLAIN_H;
        int x = area.left();
        int y = area.top();
        graphics.blit(BLANK, x, y, 0, 0, area.width(), topH, SHEET, SHEET);
        for (int drawn = topH; drawn < area.height() - b; drawn += PANEL_PLAIN_H) {
            graphics.blit(BLANK, x, y + drawn, 0, b, area.width(),
                    Math.min(PANEL_PLAIN_H, area.height() - b - drawn), SHEET, SHEET);
        }
        graphics.blit(BLANK, x, area.bottom() - b, 0, PANEL_SHEET_H - b, area.width(), b, SHEET, SHEET);
    }

    /** The station's slot sprite, stretched when the box is bigger than the 18x18 slot. */
    static void slot(GuiGraphics graphics, int x, int y, int width, int height) {
        nineSlice(graphics, GENERIC, GENERIC_SHEET, x, y, width, height, SLOT_UV, SLOT_UV, BUTTON_SPRITE, 1);
    }

    static int buttonV(InfoPanel.Style style) {
        return style == InfoPanel.Style.METAL ? ToolStationScreen.BUTTON_METAL_V : ToolStationScreen.BUTTON_V;
    }

    static void button(GuiGraphics graphics, InfoPanel.Style style, int x, int y, int width, int height,
            boolean lit) {
        int u = lit ? ToolStationScreen.BUTTON_HOVER_U : ToolStationScreen.BUTTON_IDLE_U;
        nineSlice(graphics, ToolStationScreen.ICONS, SHEET, x, y, width, height, u, buttonV(style),
                BUTTON_SPRITE, BUTTON_BORDER);
    }

    private static void nineSlice(GuiGraphics graphics, ResourceLocation texture, int sheet, int x, int y, int width,
            int height, int u, int v, int size, int border) {
        int[] dx = {0, border, width - border};
        int[] dy = {0, border, height - border};
        int[] dw = {border, width - border * 2, border};
        int[] dh = {border, height - border * 2, border};
        int[] s = {0, border, size - border};
        int[] sw = {border, size - border * 2, border};
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                graphics.blit(texture, x + dx[column], y + dy[row], dw[column], dh[row],
                        u + s[column], v + s[row], sw[column], sw[row], sheet, sheet);
            }
        }
    }

    /** The list row behind a material or bookmark: lit under the cursor, lighter still when it is the one in use. */
    static void row(GuiGraphics graphics, ScreenRectangle cell, boolean selected, boolean hovered) {
        if (selected || hovered) {
            graphics.fill(cell.left(), cell.top(), cell.right(), cell.bottom(), selected ? SELECTED_FILL : HOVER_FILL);
        }
    }

    /** {@code text} cut to {@code width} with an ellipsis when it is longer. */
    static FormattedCharSequence fit(Font font, FormattedText text, int width) {
        if (font.width(text) <= width) {
            return Language.getInstance().getVisualOrder(text);
        }
        FormattedText cut = font.substrByWidth(text, Math.max(0, width - font.width(CommonComponents.ELLIPSIS)));
        return Language.getInstance().getVisualOrder(FormattedText.composite(cut, CommonComponents.ELLIPSIS));
    }

    /** Drawing an item leaves blending off, which turns the translucent art after it opaque (issue #84). */
    static void restoreBlending() {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }

    /** The small square {@code -} and {@code +} at the end of a modifier row. */
    static void stepButton(GuiGraphics graphics, ScreenRectangle area, boolean plus, boolean active, boolean hovered) {
        int color = !active ? 0xFF6A6A6A : hovered ? 0xFFFFFFFF : LIGHT_TEXT;
        graphics.fill(area.left(), area.top(), area.right(), area.bottom(), active && hovered ? 0xFF7A7A7A : 0xFF3A3A3A);
        graphics.renderOutline(area.left(), area.top(), area.width(), area.height(), color);
        int x = area.left() + area.width() / 2;
        int y = area.top() + area.height() / 2;
        graphics.fill(x - 2, y, x + 3, y + 1, color);
        if (plus) {
            graphics.fill(x, y - 2, x + 1, y + 3, color);
        }
    }

    private static boolean keyboardFocus(AbstractWidget widget) {
        return widget.isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard();
    }

    private static void focusOutline(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.renderOutline(x, y, width, height, FOCUS_OUTLINE);
    }

    // ------------------------------------------------------------------ widgets

    /** A text button in the station's wood or metal. A label that does not fit is cut and shown on hover. */
    static final class TextButton extends AbstractButton {
        private final InfoPanel.Style style;
        private final Runnable action;
        private ItemStack icon = ItemStack.EMPTY;

        TextButton(InfoPanel.Style style, Component label, Runnable action) {
            super(0, 0, 0, 0, label);
            this.style = style;
            this.action = action;
        }

        /** Draws {@code item} before the label. */
        TextButton withIcon(ItemStack item) {
            icon = item;
            return this;
        }

        void place(ScreenRectangle area) {
            setRectangle(area.width(), area.height(), area.left(), area.top());
            label(getMessage(), null);
        }

        /** Sets the label, and as tooltip {@code hint}, or the label itself when it is cut. */
        void label(Component label, @Nullable Component hint) {
            setMessage(label);
            boolean cut = Minecraft.getInstance().font.width(label) > width - BUTTON_BORDER * 2;
            setTooltip(hint != null ? Tooltip.create(hint) : cut ? Tooltip.create(label) : null);
        }

        @Override
        public void onPress() {
            action.run();
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            Font font = Minecraft.getInstance().font;
            button(graphics, style, getX(), getY(), width, height, active && isHoveredOrFocused());
            int iconW = icon.isEmpty() ? 0 : ICON_W;
            FormattedCharSequence text = fit(font, getMessage(), width - BUTTON_BORDER * 2 - iconW);
            int textX = getX() + (width - font.width(text) + iconW) / 2;
            if (iconW > 0) {
                graphics.renderItem(icon, textX - iconW, getY() + (height - 16) / 2);
                restoreBlending();
            }
            graphics.drawString(font, text, textX, getY() + (height - 8) / 2,
                    active ? DARK_TEXT : DISABLED_TEXT, false);
            if (keyboardFocus(this)) {
                focusOutline(graphics, getX(), getY(), width, height);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    /** A {@link StationScreen} tab: the same vanilla creative tab sprites, an icon and a tooltip. */
    static final class Tab extends AbstractButton {
        private static final int SPRITE_H = 32;
        private final Consumer<GuiGraphics> icon;
        private final BooleanSupplier selected;
        private final Runnable action;
        private int index;

        Tab(Component label, Consumer<GuiGraphics> icon, BooleanSupplier selected, Runnable action) {
            super(0, 0, 0, 0, label);
            this.icon = icon;
            this.selected = selected;
            this.action = action;
            setTooltip(Tooltip.create(label));
        }

        void place(ScreenRectangle area, int index) {
            setRectangle(area.width(), area.height(), area.left(), area.top());
            this.index = index;
        }

        @Override
        public void onPress() {
            action.run();
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            boolean on = selected.getAsBoolean();
            ResourceLocation sprite = ResourceLocation.withDefaultNamespace("container/creative_inventory/tab_top_"
                    + (on ? "selected_" : "unselected_") + (index + 1));
            // Only the selected tab reaches down over the panel's edge; the others stop at it.
            graphics.blitSprite(sprite, width, SPRITE_H, 0, 0, getX(), getY(), width, on ? SPRITE_H : height);
            graphics.pose().pushPose();
            graphics.pose().translate(getX() + 5, getY() + 9, 0.0F);
            icon.accept(graphics);
            graphics.pose().popPose();
            restoreBlending();
            if (keyboardFocus(this)) {
                focusOutline(graphics, getX(), getY(), width, height);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    /** A text field in the info panel's dark frame. The whole frame takes the click, not just the text line. */
    static final class TextBox extends EditBox {
        private static final int PAD = 4;
        private final Font font;
        private final Component hintText;

        TextBox(Font font, Component label, Component hint) {
            super(font, 0, 0, 0, 0, label);
            this.font = font;
            this.hintText = hint;
            setBordered(false);
            setTooltip(Tooltip.create(label));
        }

        void place(ScreenRectangle area) {
            setRectangle(area.width() - PAD * 2, area.height() - PAD * 2, area.left() + PAD, area.top() + PAD);
        }

        private boolean inFrame(double mouseX, double mouseY) {
            return mouseX >= getX() - PAD && mouseX < getX() + width + PAD
                    && mouseY >= getY() - PAD && mouseY < getY() + height + PAD;
        }

        @Override
        protected boolean clicked(double mouseX, double mouseY) {
            return active && visible && inFrame(mouseX, mouseY);
        }

        @Override
        public boolean isMouseOver(double mouseX, double mouseY) {
            return active && visible && inFrame(mouseX, mouseY);
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int x = getX() - PAD;
            int y = getY() - PAD;
            InfoPanel.renderFrame(graphics, x, y, width + PAD * 2, height + PAD * 2, InfoPanel.Style.DEFAULT);
            if (isFocused()) {
                focusOutline(graphics, x + 1, y + 1, width + PAD * 2 - 2, height + PAD * 2 - 2);
            }
            super.renderWidget(graphics, mouseX, mouseY, partialTick);
            if (getValue().isEmpty() && !isFocused()) {
                graphics.drawString(font, fit(font, hintText, width), getX(), getY(), HINT_TEXT, false);
            }
        }
    }

    /** What a {@link Grid} shows: how many entries, how one is drawn and described, and what picking it does. */
    interface Entries {
        int count();

        void render(GuiGraphics graphics, int index, ScreenRectangle cell, boolean hovered);

        /** Hover text; the first line is also what the narrator reads. */
        List<Component> describe(int index);

        void pick(int index);

        /** A click at {@code mouseX} on entry {@code index}, for a row with buttons of its own. */
        default void pick(int index, ScreenRectangle cell, double mouseX) {
            pick(index);
        }

        /** A key pressed while the keyboard cursor is on entry {@code index}; whether it did something. */
        default boolean key(int index, int keyCode) {
            return false;
        }
    }

    /**
     * A scrolling grid or list: the tool buttons, the part buttons, the materials and the bookmarks.
     * One stop in the Tab order; the arrow keys move between its cells and Enter or Space picks one.
     */
    static final class Grid extends AbstractWidget {
        private static final int FRAME_PAD = InfoPanel.BORDER + 1;
        private final InfoPanel.Style style;
        private final boolean framed;
        private final Entries entries;
        private PlannerLayout.Cells cells = new PlannerLayout.Cells(ScreenRectangle.empty(), 1, 1, 0);
        private int scroll;
        private int cursor;
        private boolean sliding;

        Grid(InfoPanel.Style style, boolean framed, Component label, Entries entries) {
            super(0, 0, 0, 0, label);
            this.style = style;
            this.framed = framed;
            this.entries = entries;
        }

        /** A framed one-column list filling {@code area}. */
        void placeList(ScreenRectangle area) {
            ScreenRectangle inner = new ScreenRectangle(area.left() + FRAME_PAD, area.top() + FRAME_PAD,
                    area.width() - FRAME_PAD * 2, area.height() - FRAME_PAD * 2);
            place(area, new PlannerLayout.Cells(inner, inner.width(), PlannerLayout.LIST_ROW, entries.count()));
        }

        void place(ScreenRectangle area, PlannerLayout.Cells cells) {
            setRectangle(area.width(), area.height(), area.left(), area.top());
            this.cells = cells;
            scroll = Math.clamp(scroll, 0, cells.maxScroll());
            cursor = Math.clamp(cursor, 0, Math.max(0, cells.count() - 1));
        }

        /** Re-reads the entry count after the list changed. */
        void update() {
            place(getRectangle(), new PlannerLayout.Cells(cells.area(), cells.cellW(), cells.cellH(), entries.count()));
        }

        /** Scrolls to entry {@code index} and puts the keyboard cursor on it. */
        void reveal(int index) {
            if (index >= 0 && index < cells.count()) {
                cursor = index;
                scroll = cells.scrollTo(index, scroll);
            }
        }

        int scroll() {
            return scroll;
        }

        ScreenRectangle cell(int index) {
            return cells.cell(index, scroll);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            if (framed) {
                InfoPanel.renderFrame(graphics, getX(), getY(), width, height, style);
            }
            int hovered = cells.indexAt(mouseX, mouseY, scroll);
            for (int i = cells.firstIndex(scroll); i < cells.endIndex(scroll); i++) {
                entries.render(graphics, i, cells.cell(i, scroll), i == hovered);
            }
            if (cells.maxScroll() > 0) {
                InfoPanel.renderSlider(graphics, style, sliderX(), cells.area().top(), cells.area().height(),
                        scroll, cells.maxScroll());
            }
            if (keyboardFocus(this) && cells.count() > 0) {
                ScreenRectangle cell = cells.cell(cursor, scroll);
                focusOutline(graphics, cell.left(), cell.top(), cell.width(), cell.height());
            }
            if (hovered >= 0 && !sliding && Minecraft.getInstance().screen != null) {
                Font font = Minecraft.getInstance().font;
                Minecraft.getInstance().screen.setTooltipForNextRenderPass(entries.describe(hovered).stream()
                        .flatMap(line -> font.split(line, 170).stream()).toList());
            }
        }

        private int sliderX() {
            return cells.area().right() - InfoPanel.SLIDER_W;
        }

        private void slide(double mouseY) {
            scroll = InfoPanel.scrollAt(cells.area().top(), cells.area().height(), cells.maxScroll(), mouseY);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (!active || !visible || button != InputConstants.MOUSE_BUTTON_LEFT || !isMouseOver(mouseX, mouseY)) {
                return false;
            }
            if (cells.maxScroll() > 0 && mouseX >= sliderX() - 1) {
                sliding = true;
                slide(mouseY);
                return true;
            }
            int index = cells.indexAt(mouseX, mouseY, scroll);
            if (index < 0) {
                return false;
            }
            cursor = index;
            playDownSound(Minecraft.getInstance().getSoundManager());
            entries.pick(index, cells.cell(index, scroll), mouseX);
            return true;
        }

        @Override
        public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
            if (sliding) {
                slide(mouseY);
            }
            return sliding;
        }

        @Override
        public boolean mouseReleased(double mouseX, double mouseY, int button) {
            boolean wasSliding = sliding;
            sliding = false;
            return wasSliding;
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            if (cells.maxScroll() == 0) {
                return false;
            }
            scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, cells.maxScroll());
            return true;
        }

        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if (!active || !visible || cells.count() == 0) {
                return false;
            }
            if (CommonInputs.selected(keyCode)) {
                playDownSound(Minecraft.getInstance().getSoundManager());
                entries.pick(cursor);
                return true;
            }
            if (entries.key(cursor, keyCode)) {
                return true;
            }
            int columns = cells.columns();
            int next = switch (keyCode) {
                case InputConstants.KEY_UP -> cursor - columns;
                case InputConstants.KEY_DOWN -> cursor + columns;
                case InputConstants.KEY_LEFT -> cursor % columns == 0 ? -1 : cursor - 1;
                case InputConstants.KEY_RIGHT -> cursor % columns == columns - 1 ? -1 : cursor + 1;
                default -> -1;
            };
            if (next < 0 || next >= cells.count()) {
                return false; // past the edge: vanilla's arrow navigation moves on to the next widget
            }
            reveal(next);
            return true;
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            output.add(NarratedElementType.TITLE, getMessage());
            if (cells.count() > 0) {
                output.add(NarratedElementType.POSITION, entries.describe(cursor).get(0));
            }
        }
    }
}
