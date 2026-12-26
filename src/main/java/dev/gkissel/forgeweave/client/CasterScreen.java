package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.caster.CastTarget;
import dev.gkissel.forgeweave.caster.CasterView;
import dev.gkissel.forgeweave.menu.CasterMenu;
import dev.gkissel.forgeweave.menu.SelectCastPayload;

/**
 * What the seared Caster's screen and the Alloy Caster's share: input on the left, output on the right,
 * and between them the fuel, the flame and the arrow, the selected cast and a line saying what is going on.
 *
 * <p>The sheets are original art from {@code scripts/generate_seared_caster_textures.py}, which draws
 * every frame at the coordinates used here. The pieces both screens use are on the seared Caster's.
 */
abstract class CasterScreen<M extends CasterMenu> extends AbstractContainerScreen<M> implements StationExtraAreas {
    static final Identifier SHEET =
            Identifier.fromNamespaceAndPath(Forgeweave.MODID, "textures/gui/seared_caster.png");
    static final int SHEET_SIZE = 256;
    /** The basin shows the side of its block. */
    private static final Identifier BASIN =
            Identifier.fromNamespaceAndPath(Forgeweave.MODID, "textures/derived/block/casting_basin_side.png");

    private static final int LABEL_Y = 6;
    private static final int SIDE_LABEL_Y = 14;
    private static final int HOST_RIGHT = 168;

    static final int FLUID_X = 8;
    static final int GAUGE_Y = 18;
    static final int GAUGE_HEIGHT = 52;
    private static final int FUEL_X = 65;
    private static final int FUEL_WIDTH = 12;

    static final int BATCH_X = 85;
    private static final int FLAME_X = 105;
    private static final int FLAME_Y = 19;
    private static final int FLAME_SIZE = 14;
    private static final int ARROW_X = 122;
    private static final int ARROW_WIDTH = 24;
    private static final int ARROW_HEIGHT = 17;
    private static final int CAST_X = 150;
    static final int LINE_Y = 18;

    private static final int STATUS_X = 7;
    private static final int STATUS_Y = 99;
    private static final int STATUS_WIDTH = 162;
    private static final int STATUS_HEIGHT = 13;

    static final int TEXT_COLOR = 0xFF404040;
    private static final int HOST_COLOR = 0xFF6E6E6E;
    static final int DEFAULT_COLOR = 0xFFFFD860;
    private static final int ORDER_BACKGROUND = 0xE0141414;

    private static final String KEY_PREFIX = "gui.forgeweave.seared_caster.";
    private static final String SMELTERY_PREFIX = "gui.forgeweave.smeltery.";

    private final SideSettingsPanel sides =
            new SideSettingsPanel(() -> view().sides(), button -> press(CasterMenu.SIDES_BUTTON + button));
    private final CastWindow casts = new CastWindow(this);
    @Nullable
    private CastRow castRow;
    /** Whether the mouse button went down on the window with the casts, which may have closed since. */
    private boolean pressedCasts;

    private final Identifier panel;

    /** @param panel the sheet with the main panel */
    CasterScreen(M menu, Inventory playerInventory, Component title, Identifier panel) {
        super(menu, playerInventory, title, CasterMenu.PANEL_WIDTH, CasterMenu.PANEL_HEIGHT);
        this.panel = panel;
        titleLabelY = LABEL_Y;
    }

    @Override
    protected void init() {
        super.init();
        sides.place(leftPos + CasterMenu.SETTINGS_RIGHT, topPos + CasterMenu.SETTINGS_Y);
        castRow = addRenderableWidget(new CastRow(this, leftPos, topPos));
        casts.init(leftPos, topPos).forEach(this::addRenderableWidget);
    }

    final CasterView view() {
        return menu.view();
    }

    final void press(int button) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
        }
    }

    final Font font() {
        return font;
    }

    /* Choosing a cast */

    /** Whether the window with every cast is open. */
    final boolean choosesCast() {
        return casts.isOpen();
    }

    /** Opens or closes that window, and keeps the keyboard's focus in reach. */
    final void openCasts(boolean open) {
        casts.setOpen(open);
        if (!open) {
            focusCastRow();
        } else if (minecraft != null && minecraft.getLastInputType().isKeyboard() && casts.selectedCell() != null) {
            setFocused(casts.selectedCell());
        }
    }

    private void focusCastRow() {
        if (getFocused() instanceof CastWindow.Cell) {
            setFocused(castRow);
        }
    }

    /** A widget keeps the focus after a mouse click, which only means something to whoever uses the keyboard. */
    static boolean isLit(AbstractWidget widget) {
        return widget.isHovered() || widget.isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard();
    }

    final void selectCast(CastTarget cast) {
        ClientPacketDistributor.sendToServer(new SelectCastPayload(menu.containerId, cast));
        openCasts(false);
    }

    /** Whether the side settings lie on top of everything else there. */
    final boolean isCovered(double mouseX, double mouseY) {
        return sides.covers(mouseX, mouseY);
    }

    /* What each screen has of its own */

    /** The fluid gauges and whatever else belongs under the slots. */
    abstract void renderOwn(GuiGraphicsExtractor graphics, CasterView view, int mouseX, int mouseY);

    /** Returns whether the click was on something only this screen has. */
    abstract boolean clickOwn(double mouseX, double mouseY);

    abstract List<Component> ownTooltip(CasterView view, int mouseX, int mouseY);

    /* Drawing */

    @Override
    public void extractContents(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        super.extractContents(graphics);
        sides.render(graphics, mouseX, mouseY);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        super.extractBackground(graphics);
        CasterView view = view();
        graphics.blit(GuiPipeline.TEXTURED, panel, leftPos, topPos, 0, 0, imageWidth, imageHeight, SHEET_SIZE, SHEET_SIZE);
        for (int x : new int[] {CasterMenu.INPUT_PANEL_X, CasterMenu.OUTPUT_PANEL_X}) {
            graphics.blit(GuiPipeline.TEXTURED, SHEET, leftPos + x, topPos + CasterMenu.SIDE_Y, 176, 0,
                    CasterMenu.SIDE_WIDTH, CasterMenu.SIDE_HEIGHT, SHEET_SIZE, SHEET_SIZE);
        }
        renderOwn(graphics, view, mouseX, mouseY);
        if (view.hasFuel()) {
            renderFuel(graphics, view);
        }
        if (!view.fromTank()) {
            graphics.blit(GuiPipeline.TEXTURED, SHEET, leftPos + FLAME_X, topPos + FLAME_Y, 216, view.heating() ? 94 : 80, FLAME_SIZE, FLAME_SIZE, SHEET_SIZE, SHEET_SIZE);
        }
        graphics.blit(GuiPipeline.TEXTURED, SHEET, leftPos + ARROW_X, topPos + LINE_Y, 192, 80, ARROW_WIDTH, ARROW_HEIGHT, SHEET_SIZE, SHEET_SIZE);
        graphics.blit(GuiPipeline.TEXTURED, SHEET, leftPos + ARROW_X, topPos + LINE_Y, 192, 97,
                ARROW_WIDTH * view.progress() / CasterView.FULL, ARROW_HEIGHT, SHEET_SIZE, SHEET_SIZE);

        renderCast(graphics, view.active(), leftPos + CAST_X, topPos + LINE_Y);
        casts.renderBack(graphics);
    }

    /** A cast as its item, or the flat side of the basin. */
    static void renderCast(GuiGraphicsExtractor graphics, CastTarget cast, int x, int y) {
        if (cast.isBasin()) {
            basin(graphics, x, y);
        } else {
            graphics.item(cast.icon(), x, y);
        }
    }

    @Override
    protected void updateSlotWidgets() {
        SlotWidget.TooltipProvider tooltips = this::slotTooltip;
        setSlotWidgets(menu.slots.stream().<SlotWidget>map(slot -> new CasterSlot(slot, tooltips)).toList());
    }

    /**
     * A slot of a Caster. The window with the casts lies on top of the inventory, and in a narrow window
     * the side settings lie on top of some slots. All of those are out of reach meanwhile.
     */
    private final class CasterSlot extends SlotWidget {
        private CasterSlot(Slot slot, TooltipProvider tooltips) {
            super(slot, CasterScreen.this.minecraft, imageWidth, leftPos, topPos, tooltips);
        }

        @Override
        protected boolean areCoordinatesInRectangle(double x, double y) {
            return !sides.covers(x, y) && !casts.covers(x, y) && super.areCoordinatesInRectangle(x, y);
        }

        /** Nothing shows through the window with the casts. */
        @Override
        public boolean isVisible() {
            return super.isVisible() && !casts.covers(getX() + 1, getY() + 1);
        }

        /** The highlight goes over the cast of an order as well as over its stack. */
        @Override
        protected void extractSlotHighlight(GuiGraphicsExtractor graphics, Identifier sprite) {
            if (sprite.equals(SLOT_HIGHLIGHT_FRONT_SPRITE)) {
                renderOrder(graphics, slot(), getX(), getY());
            }
            super.extractSlotHighlight(graphics, sprite);
        }
    }

    private void renderFuel(GuiGraphicsExtractor graphics, CasterView view) {
        graphics.blit(GuiPipeline.TEXTURED, SHEET, leftPos + FUEL_X - 1, topPos + GAUGE_Y - 1, 176, 80, FUEL_WIDTH + 2, GAUGE_HEIGHT + 2, SHEET_SIZE, SHEET_SIZE);
        // An energized tank never uses up its fuel sample, so its gauge follows the energy.
        boolean electric = view.energyCapacity() > 0;
        long amount = electric ? view.energy() : view.fuel().getAmount();
        int full = electric ? view.energyCapacity() : SearedTankBlockEntity.CAPACITY;
        int height = (int) Math.min(GAUGE_HEIGHT, GAUGE_HEIGHT * amount / full);
        SmelteryScreen.renderFluid(graphics, view.fuel(), leftPos + FUEL_X, topPos + GAUGE_Y + GAUGE_HEIGHT - height,
                FUEL_WIDTH, height);
    }

    static void basin(GuiGraphicsExtractor graphics, int x, int y) {
        graphics.blit(GuiPipeline.TEXTURED, BASIN, x, y, 0, 0, 16, 16, 16, 16);
    }

    /** An order's cast, small, in the corner of its slot. */
    private void renderOrder(GuiGraphicsExtractor graphics, Slot slot, int x, int y) {
        CastTarget target = orderIn(slot);
        if (!target.isFixed() || !slot.hasItem()) {
            return;
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.fill(0, 0, 9, 9, ORDER_BACKGROUND);
        graphics.pose().translate(0.5F, 0.5F);
        graphics.pose().scale(0.5F, 0.5F);
        renderCast(graphics, target, 0, 0);
        graphics.pose().popMatrix();
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics) {
        CasterView view = view();
        graphics.text(font, title, titleLabelX, titleLabelY, TEXT_COLOR, false);
        int room = HOST_RIGHT - titleLabelX - font.width(title) - 4;
        FormattedCharSequence host = shorten(view.host(), room);
        graphics.text(font, host, HOST_RIGHT - font.width(host), titleLabelY, HOST_COLOR, false);
        graphics.text(font, translate("input"), CasterMenu.INPUT_PANEL_X + 7, SIDE_LABEL_Y, TEXT_COLOR, false);
        graphics.text(font, translate("output"), CasterMenu.OUTPUT_PANEL_X + 7, SIDE_LABEL_Y, TEXT_COLOR, false);
        if (casts.isOpen()) {
            graphics.text(font, translate("choose_a_cast"), CastWindow.TITLE_X, CastWindow.TITLE_Y, TEXT_COLOR, false);
        } else {
            graphics.text(font, shorten(view.status().text(), STATUS_WIDTH - 8), STATUS_X + 4, STATUS_Y + 3,
                    ARGB.opaque(view.status().level().color()), false);
        }
    }

    /** {@code text}, cut to {@code width} with an ellipsis when it is longer. */
    final FormattedCharSequence shorten(Component text, int width) {
        return shorten(font, text, width);
    }

    static FormattedCharSequence shorten(Font font, Component text, int width) {
        if (font.width(text) <= width) {
            return text.getVisualOrderText();
        }
        return FormattedCharSequence.composite(
                Component.literal(font.substrByWidth(text, width - font.width("...")).getString(text.getString().length())).getVisualOrderText(),
                Component.literal("...").getVisualOrderText());
    }

    /* Clicking */

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (sides.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        pressedCasts = casts.covers(mouseX, mouseY);
        if (button == 0 && menu.getCarried().isEmpty() && clickOwn(mouseX, mouseY)) {
            return true;
        }
        boolean clicked = WidgetClicks.click(this, event, doubleClick) || super.mouseClicked(event, doubleClick);
        if (!casts.isOpen()) {
            focusCastRow(); // the clicked cast is gone with its window
        }
        return clicked;
    }

    /** The slot that appears under the mouse when a pick closes the window must not take the carried stack. */
    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (pressedCasts) {
            pressedCasts = false;
            setDragging(false);
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (casts.covers(mouseX, mouseY)) {
            casts.scrollBy(-(int) Math.signum(scrollY));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return casts.keyPressed(event) || super.keyPressed(event);
    }

    /**
     * The window with the casts lies on top of the inventory, and in a narrow window the side settings lie on
     * top of some slots. All of those are out of reach meanwhile.
     */
    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        return !sides.covers(mouseX, mouseY) && !casts.covers(mouseX, mouseY) && super.isHovering(x, y, width, height, mouseX, mouseY);
    }

    /** The side panels are part of the screen, so dropping a stack on their frame doesn't throw it out. */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY) {
        return super.hasClickedOutside(mouseX, mouseY) && !casts.covers(mouseX, mouseY)
                && extraGuiAreas().stream().noneMatch(area -> area.contains((int) mouseX, (int) mouseY));
    }

    @Override
    public List<Rect2i> extraGuiAreas() {
        return List.of(sidePanel(CasterMenu.INPUT_PANEL_X), sidePanel(CasterMenu.OUTPUT_PANEL_X),
                sides.area());
    }

    private Rect2i sidePanel(int x) {
        return new Rect2i(leftPos + x, topPos + CasterMenu.SIDE_Y, CasterMenu.SIDE_WIDTH, CasterMenu.SIDE_HEIGHT);
    }

    /* Tooltips */

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        extractWidgetTooltip(graphics, graphics.mouseX(), graphics.mouseY());
    }

    private void extractWidgetTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        List<Component> tooltip = tooltipAt(mouseX, mouseY);
        if (!tooltip.isEmpty() && menu.getCarried().isEmpty()) {
            graphics.setComponentTooltipForNextFrame(font, tooltip, mouseX, mouseY);
        }
    }

    private List<Component> tooltipAt(int mouseX, int mouseY) {
        CasterView view = view();
        if (sides.covers(mouseX, mouseY)) {
            return sides.tooltip(mouseX, mouseY);
        }
        if (view.hasFuel() && isHovering(FUEL_X, GAUGE_Y, FUEL_WIDTH, GAUGE_HEIGHT, mouseX, mouseY)) {
            return fuelTooltip(view);
        }
        if (view.active().isFixed() && isHovering(CAST_X, LINE_Y, 16, 16, mouseX, mouseY)) {
            return List.of(view.active().name());
        }
        if (font.width(view.status().text()) > STATUS_WIDTH - 8
                && isHovering(STATUS_X, STATUS_Y, STATUS_WIDTH, STATUS_HEIGHT, mouseX, mouseY)) {
            return List.of(view.status().text());
        }
        return ownTooltip(view, mouseX, mouseY);
    }

    private Tooltip slotTooltip(Slot slot, ItemStack stack) {
        List<Component> tooltip = new ArrayList<>(getTooltipFromItem(Minecraft.getInstance(), stack));
        if (orderIn(slot).isFixed()) {
            tooltip.add(translate("ordered_with", orderIn(slot).name()).withStyle(ChatFormatting.GRAY));
        }
        return Tooltip.createForItem(tooltip, stack);
    }

    /** The cast that the stack in {@code slot} was ordered with, or {@link CastTarget#DEFAULT}. */
    private CastTarget orderIn(Slot slot) {
        int input = slot.index - CasterMenu.INPUT_START;
        return input >= 0 && input < view().targets().size() ? view().target(input) : CastTarget.DEFAULT;
    }

    private List<Component> fuelTooltip(CasterView view) {
        List<Component> tooltip = new ArrayList<>();
        tooltip.add(Component.translatable(SMELTERY_PREFIX + "fuel").withStyle(ChatFormatting.WHITE));
        if (view.fuel().isEmpty()) {
            tooltip.add(Component.translatable(SMELTERY_PREFIX + "fuel.empty"));
            return tooltip;
        }
        tooltip.add(view.fuel().getHoverName().copy());
        boolean electric = view.energyCapacity() > 0;
        if (electric) {
            tooltip.add(Component.translatable("gui.forgeweave.energized_tank.energy", view.energy(), view.energyCapacity())
                    .withStyle(ChatFormatting.GRAY));
        } else {
            SmelteryScreen.addAmount(tooltip, view.fuel().getAmount(), Minecraft.getInstance().hasShiftDown(),
                    SmelteryScreen.gemValue(level(), view.fuel()));
        }
        if (view.temperature() > 0) {
            tooltip.add(Component.translatable(SMELTERY_PREFIX + "fuel.heat", TemperatureText.format(view.temperature()))
                    .withStyle(ChatFormatting.GRAY));
        } else if (electric) {
            tooltip.add(Component.translatable(SMELTERY_PREFIX + "fuel.no_energy").withStyle(ChatFormatting.DARK_RED));
        }
        return tooltip;
    }

    final Level level() {
        return minecraft == null ? null : minecraft.level;
    }

    static MutableComponent translate(String key, Object... args) {
        return Component.translatable(KEY_PREFIX + key, args);
    }

    static MutableComponent hint(String key) {
        return translate(key).withStyle(ChatFormatting.GRAY);
    }
}
