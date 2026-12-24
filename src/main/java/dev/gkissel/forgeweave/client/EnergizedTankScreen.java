package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.annotation.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.fluids.FluidStack;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.EnergizedHeat;
import dev.gkissel.forgeweave.block.EnergizedTankBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.menu.EnergizedTankMenu;
import dev.gkissel.forgeweave.menu.ForgeweaveMenus;

/**
 * The energized tank's GUI (docs/SCOPE.md M8, D-M8-11; issue #1018). The tank has no upstream
 * counterpart, so the layout and the art are original: {@code scripts/generate_station_gui.py} draws
 * the panel and every sprite on it.
 *
 * <p>From the left: the fuel sample in a gauge, with {@link SmelteryScreen}'s own fluid rendering and
 * tooltip; the energy buffer as a column of cells ({@link EnergyCells}); then what the sample heats
 * to, what a melt tick costs and how long the buffer lasts, over the overdrive switch
 * ({@link OverdriveSwitch}). Under them a strip ({@link StatusLine}) says the one thing most worth
 * knowing, which {@link EnergizedTankMenu.Status} picks. The name of the core the tank stands in is
 * at the top right, and is left out when there is none.
 *
 * <p>Every text here has a box it must stay in, because a pack can raise the numbers to ten digits
 * and a translation can be any length. A number that does not fit is shortened, words are cut with an
 * ellipsis, and hovering either gives the whole of it.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class EnergizedTankScreen extends AbstractContainerScreen<EnergizedTankMenu> {
    private static final ResourceLocation PANEL =
            ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "textures/gui/energized_tank.png");
    private static final ResourceLocation GAUGE_MARKS =
            ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "station/gauge_marks");
    private static final int SHEET = 256;

    /** The title row, shared by the tank's name on the left and the core's on the right. */
    private static final int HEADER_X = 8;
    private static final int HEADER_Y = 6;
    private static final int HEADER_WIDTH = 160;
    private static final int HEADER_GAP = 6;
    /** What the core's name keeps when a long title wants the whole row. */
    private static final int CORE_MIN_WIDTH = 50;

    private static final int GAUGE_X = 8;
    private static final int GAUGE_Y = 18;
    private static final int GAUGE_SIZE = 52;

    private static final int CELLS_X = 64;
    private static final int CELLS_Y = 17;

    private static final int ROWS_X = 87;
    private static final int ROWS_Y = 18;
    private static final int ROWS_WIDTH = 82;
    private static final int ROW_HEIGHT = 11;
    private static final int ROW_GAP = 4;
    /** Leaves the label room for a letter or two and its ellipsis. */
    private static final int VALUE_MAX_WIDTH = 60;

    private static final int SWITCH_X = 139;
    private static final int SWITCH_Y = 54;
    private static final int SWITCH_LABEL_Y = 59;
    private static final int SWITCH_LABEL_WIDTH = SWITCH_X - ROWS_X - 1;

    private static final int STATUS_X = 7;
    private static final int STATUS_Y = 75;
    private static final int STATUS_WIDTH = 162;

    private static final int LINE_HEIGHT = 9;
    private static final int TOOLTIP_WIDTH = 200;

    private static final int TEXT_COLOR = 0x404040;
    private static final int LABEL_COLOR = 0x6E6E6E;
    private static final int OVERDRIVE_COLOR = 0xC23A10;

    private static final Component DASH = Component.literal("-");

    private static final String KEY_PREFIX = "gui.forgeweave.energized_tank.";

    private OverdriveSwitch overdrive;
    @Nullable
    private Component overdriveTooltip;

    /** One line of the right-hand column: its name, what it reads and what hovering it says. */
    private record Row(Component label, Component value, Component tooltip) {}

    public EnergizedTankScreen(EnergizedTankMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        imageWidth = EnergizedTankMenu.PANEL_WIDTH;
        imageHeight = EnergizedTankMenu.PANEL_HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        overdrive = addRenderableWidget(new OverdriveSwitch(leftPos + SWITCH_X, topPos + SWITCH_Y,
                () -> menu.overdrive(level()), this::pressOverdrive));
        overdriveTooltip = null;
        refreshOverdrive();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        refreshOverdrive();
    }

    /**
     * The switch follows the tank, which another player or a config change can move under us. The
     * tooltip is only replaced when its words change, so its hover state survives the tick.
     */
    private void refreshOverdrive() {
        overdrive.active = menu.active();
        overdrive.setMessage(translate(menu.overdrive(level()) ? "overdrive.on" : "overdrive.off"));
        Component tooltip = menu.active()
                ? translate("overdrive.tooltip", factor(ForgeweaveConfig.energizedTankOverdriveProgress()),
                        factor(ForgeweaveConfig.energizedTankOverdriveCost()))
                : translate("status.disabled");
        if (!tooltip.equals(overdriveTooltip)) {
            overdriveTooltip = tooltip;
            overdrive.setTooltip(Tooltip.create(tooltip));
        }
    }

    /** The one mutation: the server flips the saved flag -- see {@link EnergizedTankMenu#clickMenuButton}. */
    private void pressOverdrive() {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, EnergizedTankMenu.OVERDRIVE_BUTTON);
        }
    }

    // ------------------------------------------------------------------ drawing

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(PANEL, leftPos, topPos, 0, 0, imageWidth, imageHeight, SHEET, SHEET);
        FluidStack sample = menu.sample(level());
        if (!sample.isEmpty()) {
            int height = Math.min(GAUGE_SIZE,
                    GAUGE_SIZE * sample.getAmount() / EnergizedTankBlockEntity.SAMPLE_CAPACITY);
            SmelteryScreen.renderFluid(graphics, sample, leftPos + GAUGE_X,
                    topPos + GAUGE_Y + GAUGE_SIZE - height, GAUGE_SIZE, height);
        }
        graphics.blitSprite(GAUGE_MARKS, leftPos + GAUGE_X, topPos + GAUGE_Y, GAUGE_SIZE, GAUGE_SIZE);
        EnergyCells.render(graphics, leftPos + CELLS_X, topPos + CELLS_Y, cellsLit(), overdriven());
        StatusLine.render(graphics, font, leftPos + STATUS_X, topPos + STATUS_Y, STATUS_WIDTH, statusText(),
                tone(status()));
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        Component core = coreName();
        int coreWidth = coreWidth(core);
        graphics.drawString(font, PlannerWidgets.fit(font, title, titleWidth(coreWidth)), HEADER_X, HEADER_Y,
                TEXT_COLOR, false);
        if (core != null) {
            graphics.drawString(font, PlannerWidgets.fit(font, core, coreWidth),
                    HEADER_X + HEADER_WIDTH - coreWidth, HEADER_Y, LABEL_COLOR, false);
        }
        List<Row> rows = rows();
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int y = ROWS_Y + i * ROW_HEIGHT;
            int valueWidth = Math.min(font.width(row.value()), VALUE_MAX_WIDTH);
            graphics.drawString(font, PlannerWidgets.fit(font, row.label(), ROWS_WIDTH - valueWidth - ROW_GAP),
                    ROWS_X, y, LABEL_COLOR, false);
            graphics.drawString(font, PlannerWidgets.fit(font, row.value(), valueWidth),
                    ROWS_X + ROWS_WIDTH - valueWidth, y, TEXT_COLOR, false);
        }
        graphics.drawString(font, PlannerWidgets.fit(font, translate("overdrive"), SWITCH_LABEL_WIDTH),
                ROWS_X, SWITCH_LABEL_Y, overdriven() ? OVERDRIVE_COLOR : LABEL_COLOR, false);
    }

    /** The column's three lines. A tank that heats nothing has no numbers to give, so all three dash. */
    private List<Row> rows() {
        int heat = menu.temperature(level());
        int cost = menu.costPerMeltTick(level());
        Component lasts = cost > 0 ? duration(EnergizedHeat.secondsLeft(menu.energy(level()), cost)) : DASH;
        return List.of(
                new Row(translate("heat"), heat > 0 ? TemperatureText.format(heat) : DASH, translate("heat.tooltip")),
                new Row(translate("cost"), cost > 0 ? costText(cost) : DASH, cost > 0
                        ? translate("cost.tooltip", EnergyCells.exact(cost),
                                factor(SmelteryControllerBlockEntity.MELT_INTERVAL_TICKS / 20.0D))
                        : translate("cost.tooltip.none")),
                new Row(translate("lasts"), lasts, translate("lasts.tooltip")));
    }

    /** The exact cost when the column has room for it beside its label, a shortened one when not. */
    private Component costText(int cost) {
        Component exact = translate("cost.value", EnergyCells.exact(cost));
        return font.width(exact) <= Math.min(VALUE_MAX_WIDTH, ROWS_WIDTH - ROW_GAP - font.width(translate("cost"))) ? exact
                : translate("cost.value", EnergyCells.shortened(cost));
    }

    /** {@code seconds} as its two largest units, e.g. {@code 1m 50s} or {@code 2h 05m}. */
    static Component duration(long seconds) {
        if (seconds < 3600) {
            return translate("duration.minutes", seconds / 60, padded(seconds % 60));
        }
        if (seconds < 86_400) {
            return translate("duration.hours", seconds / 3600, padded(seconds % 3600 / 60));
        }
        return translate("duration.days", seconds / 86_400, padded(seconds % 86_400 / 3600));
    }

    private static String padded(long number) {
        return String.format(Locale.ROOT, "%02d", number);
    }

    /** A config multiplier without trailing zeros: 2.0 is "2", 1.25 is "1.25". */
    public static String factor(double value) {
        String text = String.format(Locale.ROOT, "%.2f", value);
        return text.replaceAll("\\.?0+$", "");
    }

    private int cellsLit() {
        return EnergyCells.lit(menu.energy(level()), menu.energyCapacity(level()), menu.affordable(level()));
    }

    /** Whether overdrive is on and means anything: a tank switched off in the config has none. */
    private boolean overdriven() {
        return menu.active() && menu.overdrive(level());
    }

    // ------------------------------------------------------------------ status

    private EnergizedTankMenu.Status status() {
        return menu.status(level(), cellsLit() > 0);
    }

    private Component statusText() {
        return switch (status()) {
            case DISABLED -> translate("status.disabled");
            case NO_SAMPLE -> translate("status.no_sample");
            case NO_ENERGY -> translate("status.no_energy");
            case LOW_ENERGY -> translate("status.low_energy");
            case NOT_FORMED -> translate("status.not_formed");
            case OVERDRIVE -> translate("status.overdrive", factor(ForgeweaveConfig.energizedTankOverdriveProgress()),
                    factor(ForgeweaveConfig.energizedTankOverdriveCost()));
            case IDLE -> translate("status.idle");
            case HEATING -> translate("status.heating");
        };
    }

    private static StatusLine.Tone tone(EnergizedTankMenu.Status status) {
        return switch (status) {
            case DISABLED, NO_ENERGY, LOW_ENERGY -> StatusLine.Tone.BAD;
            case NO_SAMPLE, NOT_FORMED, OVERDRIVE -> StatusLine.Tone.NOTICE;
            case IDLE -> StatusLine.Tone.QUIET;
            case HEATING -> StatusLine.Tone.GOOD;
        };
    }

    // ------------------------------------------------------------------ header

    @Nullable
    private Component coreName() {
        Block core = menu.core();
        return core == null ? null : core.getName();
    }

    /** The core's share of the title row: what it needs, or what the title leaves it. */
    private int coreWidth(@Nullable Component core) {
        return core == null ? 0
                : Math.min(font.width(core), Math.max(CORE_MIN_WIDTH, HEADER_WIDTH - HEADER_GAP - font.width(title)));
    }

    private static int titleWidth(int coreWidth) {
        return coreWidth == 0 ? HEADER_WIDTH : HEADER_WIDTH - HEADER_GAP - coreWidth;
    }

    // ------------------------------------------------------------------ tooltips

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
        if (isHovering(GAUGE_X, GAUGE_Y, GAUGE_SIZE, GAUGE_SIZE, mouseX, mouseY)) {
            graphics.renderComponentTooltip(font, sampleTooltip(), mouseX, mouseY);
            return;
        }
        Component text = textTooltip(mouseX, mouseY);
        if (text != null) {
            graphics.renderTooltip(font, font.split(text, TOOLTIP_WIDTH), mouseX, mouseY);
        }
    }

    /** The hover for everything but the gauge and the switch: an explanation, or text that was cut short. */
    @Nullable
    private Component textTooltip(int mouseX, int mouseY) {
        if (isHovering(CELLS_X, CELLS_Y, EnergyCells.WIDTH, EnergyCells.HEIGHT, mouseX, mouseY)) {
            return EnergyCells.tooltip(menu.energy(level()), menu.energyCapacity(level()));
        }
        List<Row> rows = rows();
        for (int i = 0; i < rows.size(); i++) {
            if (isHovering(ROWS_X, ROWS_Y + i * ROW_HEIGHT, ROWS_WIDTH, LINE_HEIGHT, mouseX, mouseY)) {
                Row row = rows.get(i);
                return font.width(row.value()) <= VALUE_MAX_WIDTH ? row.tooltip()
                        : row.value().copy().append("\n").append(row.tooltip());
            }
        }
        if (isHovering(STATUS_X, STATUS_Y, STATUS_WIDTH, StatusLine.HEIGHT, mouseX, mouseY)) {
            return StatusLine.isCut(font, STATUS_WIDTH, statusText()) ? statusText() : null;
        }
        Component label = translate("overdrive");
        if (isHovering(ROWS_X, SWITCH_LABEL_Y, SWITCH_LABEL_WIDTH, LINE_HEIGHT, mouseX, mouseY)) {
            return font.width(label) > SWITCH_LABEL_WIDTH ? label : null;
        }
        Component core = coreName();
        int coreWidth = coreWidth(core);
        if (core != null && font.width(core) > coreWidth && isHovering(HEADER_X + HEADER_WIDTH - coreWidth, HEADER_Y,
                coreWidth, LINE_HEIGHT, mouseX, mouseY)) {
            return core;
        }
        int titleWidth = titleWidth(coreWidth);
        return font.width(title) > titleWidth && isHovering(HEADER_X, HEADER_Y, titleWidth, LINE_HEIGHT, mouseX, mouseY)
                ? title : null;
    }

    /** The smeltery's own fluid tooltip, or a line saying the tank is holding nothing yet. */
    private List<Component> sampleTooltip() {
        FluidStack sample = menu.sample(level());
        List<Component> tooltip = new ArrayList<>();
        if (sample.isEmpty()) {
            tooltip.add(translate("no_sample").withStyle(ChatFormatting.WHITE));
            return tooltip;
        }
        tooltip.add(sample.getHoverName().copy().withStyle(ChatFormatting.WHITE));
        SmelteryScreen.addAmount(tooltip, sample.getAmount(), Screen.hasShiftDown(), 0);
        return tooltip;
    }

    private Level level() {
        return minecraft == null ? null : minecraft.level;
    }

    private static MutableComponent translate(String key, Object... args) {
        return Component.translatable(KEY_PREFIX + key, args);
    }

    @SubscribeEvent
    static void registerScreen(RegisterMenuScreensEvent event) {
        event.register(ForgeweaveMenus.ENERGIZED_TANK.get(), EnergizedTankScreen::new);
    }
}
