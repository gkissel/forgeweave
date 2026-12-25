package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import javax.annotation.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.fluids.FluidStack;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.caster.CastRack;
import dev.gkissel.forgeweave.caster.CastTarget;
import dev.gkissel.forgeweave.caster.CasterView;
import dev.gkissel.forgeweave.menu.ForgeweaveMenus;
import dev.gkissel.forgeweave.menu.SearedCasterMenu;

/**
 * The seared Caster's screen: input on the left, output on the right, and between them the fluid, the
 * fuel, what is melting, the source buttons, the cast rack and a line saying what is going on.
 *
 * <p>The sheet is original art from {@code scripts/generate_seared_caster_textures.py}, which draws
 * every frame at the coordinates used here.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, value = Dist.CLIENT)
public class SearedCasterScreen extends AbstractContainerScreen<SearedCasterMenu> implements StationExtraAreas {
    private static final Identifier SHEET =
            Identifier.fromNamespaceAndPath(Forgeweave.MODID, "textures/gui/seared_caster.png");
    private static final int SHEET_SIZE = 256;
    /** The basin's position shows the basin block's own side. */
    private static final Identifier BASIN =
            Identifier.fromNamespaceAndPath(Forgeweave.MODID, "textures/derived/block/casting_basin_side.png");

    private static final int LABEL_Y = 6;
    private static final int SIDE_LABEL_Y = 14;
    private static final int HOST_RIGHT = 168;

    private static final int FLUID_X = 8;
    private static final int GAUGE_Y = 18;
    private static final int FLUID_WIDTH = 52;
    private static final int GAUGE_HEIGHT = 52;
    private static final int FUEL_X = 65;
    private static final int FUEL_WIDTH = 12;

    private static final int BATCH_X = 85;
    private static final int FLAME_X = 105;
    private static final int FLAME_Y = 19;
    private static final int FLAME_SIZE = 14;
    private static final int ARROW_X = 122;
    private static final int ARROW_WIDTH = 24;
    private static final int ARROW_HEIGHT = 17;
    private static final int CAST_X = 150;
    private static final int LINE_Y = 18;

    private static final int BUTTON_X = 84;
    private static final int OWN_INPUT_Y = 40;
    private static final int FROM_TANK_Y = 56;
    private static final int BUTTON_WIDTH = 85;
    private static final int BUTTON_HEIGHT = 14;

    private static final int BASIN_X = SearedCasterMenu.RACK_X + CastRack.BASIN * 18;
    private static final int STATUS_X = 7;
    private static final int STATUS_Y = 99;
    private static final int STATUS_WIDTH = 162;
    private static final int STATUS_HEIGHT = 13;

    private static final int TEXT_COLOR = 0xFF404040;
    private static final int HOST_COLOR = 0xFF6E6E6E;
    private static final int DEFAULT_COLOR = 0xFFFFD860;
    private static final int ACTIVE_COLOR = 0xFF28C83C;
    private static final int PICKED_COLOR = 0xFFFFFFFF;
    private static final int ORDER_BACKGROUND = 0xE0141414;

    private static final String KEY_PREFIX = "gui.forgeweave.seared_caster.";
    private static final String SMELTERY_PREFIX = "gui.forgeweave.smeltery.";

    private final SideSettingsPanel sides =
            new SideSettingsPanel(() -> view().sides(), button -> press(SearedCasterMenu.SIDES_BUTTON + button));

    public SearedCasterScreen(SearedCasterMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, SearedCasterMenu.PANEL_WIDTH, SearedCasterMenu.PANEL_HEIGHT);
        titleLabelY = LABEL_Y;
    }

    @Override
    protected void init() {
        super.init();
        sides.place(leftPos + SearedCasterMenu.SETTINGS_RIGHT, topPos + SearedCasterMenu.SETTINGS_Y);
        addRenderableWidget(new SourceButton(OWN_INPUT_Y, "own_input", SearedCasterMenu.OWN_INPUT_BUTTON,
                () -> !view().fromTank(), () -> view().canUseInput()));
        addRenderableWidget(new SourceButton(FROM_TANK_Y, "from_tank", SearedCasterMenu.FROM_TANK_BUTTON,
                () -> view().fromTank(), () -> view().canUseTank()));
    }

    private CasterView view() {
        return menu.view();
    }

    private void press(int button) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
        }
    }

    /* Drawing */

    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractContents(graphics, mouseX, mouseY, partialTick);
        renderMarks(graphics, view());
        sides.render(graphics, mouseX, mouseY);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        CasterView view = view();
        graphics.blit(RenderPipelines.GUI_TEXTURED, SHEET, leftPos, topPos, 0, 0, imageWidth, imageHeight, SHEET_SIZE, SHEET_SIZE);
        for (int x : new int[] {SearedCasterMenu.INPUT_PANEL_X, SearedCasterMenu.OUTPUT_PANEL_X}) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, SHEET, leftPos + x, topPos + SearedCasterMenu.SIDE_Y, 176, 0,
                    SearedCasterMenu.SIDE_WIDTH, SearedCasterMenu.SIDE_HEIGHT, SHEET_SIZE, SHEET_SIZE);
        }
        renderFluids(graphics, view);
        if (view.hasFuel()) {
            renderFuel(graphics, view);
        }
        if (!view.fromTank()) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, SHEET, leftPos + FLAME_X, topPos + FLAME_Y, 216, view.heating() ? 94 : 80, FLAME_SIZE, FLAME_SIZE, SHEET_SIZE, SHEET_SIZE);
        }
        graphics.blit(RenderPipelines.GUI_TEXTURED, SHEET, leftPos + ARROW_X, topPos + LINE_Y, 192, 80, ARROW_WIDTH, ARROW_HEIGHT, SHEET_SIZE, SHEET_SIZE);
        graphics.blit(RenderPipelines.GUI_TEXTURED, SHEET, leftPos + ARROW_X, topPos + LINE_Y, 192, 97,
                ARROW_WIDTH * view.progress() / CasterView.FULL, ARROW_HEIGHT, SHEET_SIZE, SHEET_SIZE);

        basin(graphics, leftPos + BASIN_X, topPos + SearedCasterMenu.RACK_Y);
        if (view.activePosition() == CastRack.BASIN) {
            basin(graphics, leftPos + CAST_X, topPos + LINE_Y);
        } else if (view.activePosition() >= 0) {
            graphics.item(menu.getSlot(view.activePosition()).getItem(), leftPos + CAST_X, topPos + LINE_Y);
        }
        if (!view.batch().isEmpty()) {
            graphics.item(view.batch(), leftPos + BATCH_X, topPos + LINE_Y);
            graphics.itemDecorations(font, view.batch(), leftPos + BATCH_X, topPos + LINE_Y);
        }
    }

    private void renderFluids(GuiGraphicsExtractor graphics, CasterView view) {
        int[] heights = SmelteryScreen.fluidHeights(view.fluids(), capacity(view), GAUGE_HEIGHT);
        int bottom = topPos + GAUGE_Y + GAUGE_HEIGHT;
        for (int index = 0; index < heights.length; index++) {
            bottom -= heights[index];
            SmelteryScreen.renderFluid(graphics, view.fluids().get(index), leftPos + FLUID_X, bottom, FLUID_WIDTH, heights[index]);
            if (index == view.picked()) {
                graphics.outline(leftPos + FLUID_X, bottom, FLUID_WIDTH, heights[index], PICKED_COLOR);
            }
        }
    }

    /** What a full column stands for; more when there is more than that, so every band stays inside it. */
    private static int capacity(CasterView view) {
        return Math.max(view.capacity(), view.fluids().stream().mapToInt(FluidStack::getAmount).sum());
    }

    private void renderFuel(GuiGraphicsExtractor graphics, CasterView view) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, SHEET, leftPos + FUEL_X - 1, topPos + GAUGE_Y - 1, 176, 80, FUEL_WIDTH + 2, GAUGE_HEIGHT + 2, SHEET_SIZE, SHEET_SIZE);
        // An energized tank never uses up its fuel sample, so its gauge follows the energy.
        boolean electric = view.energyCapacity() > 0;
        long amount = electric ? view.energy() : view.fuel().getAmount();
        int full = electric ? view.energyCapacity() : SearedTankBlockEntity.CAPACITY;
        int height = (int) Math.min(GAUGE_HEIGHT, GAUGE_HEIGHT * amount / full);
        SmelteryScreen.renderFluid(graphics, view.fuel(), leftPos + FUEL_X, topPos + GAUGE_Y + GAUGE_HEIGHT - height,
                FUEL_WIDTH, height);
    }

    private static void basin(GuiGraphicsExtractor graphics, int x, int y) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, BASIN, x, y, 0, 0, 16, 16, 16, 16);
    }

    /** An order's cast, small, in the corner of its slot. */
    @Override
    protected void renderSlotContents(GuiGraphicsExtractor graphics, ItemStack stack, Slot slot, @Nullable String count) {
        super.renderSlotContents(graphics, stack, slot, count);
        int input = slot.index - SearedCasterMenu.INPUT_START;
        CastTarget target = input >= 0 && input < view().targets().size() ? view().target(input) : CastTarget.DEFAULT;
        if (!target.isFixed() || stack.isEmpty()) {
            return;
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(slot.x - 1, slot.y - 1);
        graphics.fill(0, 0, 9, 9, ORDER_BACKGROUND);
        graphics.pose().translate(0.5F, 0.5F);
        graphics.pose().scale(0.5F, 0.5F);
        if (target.isBasin()) {
            basin(graphics, 0, 0);
        } else {
            graphics.item(new ItemStack(target.cast()), 0, 0);
        }
        graphics.pose().popMatrix();
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        CasterView view = view();
        graphics.text(font, title, titleLabelX, titleLabelY, TEXT_COLOR, false);
        int room = HOST_RIGHT - titleLabelX - font.width(title) - 4;
        FormattedCharSequence host = shorten(view.host(), room);
        graphics.text(font, host, HOST_RIGHT - font.width(host), titleLabelY, HOST_COLOR, false);
        graphics.text(font, translate("input"), SearedCasterMenu.INPUT_PANEL_X + 7, SIDE_LABEL_Y, TEXT_COLOR, false);
        graphics.text(font, translate("output"), SearedCasterMenu.OUTPUT_PANEL_X + 7, SIDE_LABEL_Y, TEXT_COLOR, false);
        graphics.text(font, shorten(view.status().text(), STATUS_WIDTH - 8), STATUS_X + 4, STATUS_Y + 3,
                ARGB.opaque(view.status().level().color()), false);
    }

    /** The default cast's frame and the bar under the one in use. Not a label, since the slots are drawn over those. */
    private void renderMarks(GuiGraphicsExtractor graphics, CasterView view) {
        int marked = leftPos + SearedCasterMenu.RACK_X - 1 + view.defaultPosition() * 18;
        int y = topPos + SearedCasterMenu.RACK_Y;
        graphics.outline(marked, y - 1, 18, 18, DEFAULT_COLOR);
        graphics.outline(marked + 1, y, 16, 16, DEFAULT_COLOR);
        if (view.activePosition() >= 0) {
            int x = leftPos + SearedCasterMenu.RACK_X - 1 + view.activePosition() * 18;
            graphics.fill(x + 3, y + 18, x + 15, y + 20, ACTIVE_COLOR);
        }
    }

    /** {@code text}, cut to {@code width} with an ellipsis when it is longer. */
    private FormattedCharSequence shorten(Component text, int width) {
        if (font.width(text) <= width) {
            return text.getVisualOrderText();
        }
        return FormattedCharSequence.composite(
                Component.literal(font.substrByWidth(text, width - font.width("...")).getString()).getVisualOrderText(),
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
        if (button == 0 && menu.getCarried().isEmpty()) {
            if (isHovering(BASIN_X, SearedCasterMenu.RACK_Y, 16, 16, mouseX, mouseY)) {
                press(CastRack.BASIN);
                return true;
            }
            int fluid = hoveredFluid(mouseX, mouseY);
            if (fluid >= 0 && view().fromTank()) {
                press(SearedCasterMenu.PICK_FLUID_BUTTON + fluid);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** In a narrow window the side settings lie on top of some slots, which are out of reach while they do. */
    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        return !sides.covers(mouseX, mouseY) && super.isHovering(x, y, width, height, mouseX, mouseY);
    }

    /** The side panels are part of the screen, so dropping a stack on their frame doesn't throw it out. */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return super.hasClickedOutside(mouseX, mouseY, left, top)
                && extraGuiAreas().stream().noneMatch(area -> area.contains((int) mouseX, (int) mouseY));
    }

    @Override
    public List<Rect2i> extraGuiAreas() {
        return List.of(sidePanel(SearedCasterMenu.INPUT_PANEL_X), sidePanel(SearedCasterMenu.OUTPUT_PANEL_X),
                sides.area());
    }

    private Rect2i sidePanel(int x) {
        return new Rect2i(leftPos + x, topPos + SearedCasterMenu.SIDE_Y, SearedCasterMenu.SIDE_WIDTH, SearedCasterMenu.SIDE_HEIGHT);
    }

    private int hoveredFluid(double mouseX, double mouseY) {
        return isHovering(FLUID_X, GAUGE_Y, FLUID_WIDTH, GAUGE_HEIGHT, mouseX, mouseY)
                ? SmelteryScreen.fluidAt(view().fluids(), capacity(view()), GAUGE_HEIGHT, (int) mouseY - topPos - GAUGE_Y)
                : -1;
    }

    /* Tooltips */

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractTooltip(graphics, mouseX, mouseY);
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
        if (isHovering(FLUID_X, GAUGE_Y, FLUID_WIDTH, GAUGE_HEIGHT, mouseX, mouseY)) {
            return fluidTooltip(view, hoveredFluid(mouseX, mouseY));
        }
        if (view.hasFuel() && isHovering(FUEL_X, GAUGE_Y, FUEL_WIDTH, GAUGE_HEIGHT, mouseX, mouseY)) {
            return fuelTooltip(view);
        }
        if (isHovering(BASIN_X, SearedCasterMenu.RACK_Y, 16, 16, mouseX, mouseY)) {
            return List.of(translate("basin"), hint(view.defaultPosition() == CastRack.BASIN ? "is_default" : "make_default"));
        }
        if (!view.batch().isEmpty() && isHovering(BATCH_X, LINE_Y, 16, 16, mouseX, mouseY)) {
            return List.of(view.batch().getHoverName());
        }
        if (font.width(view.status().text()) > STATUS_WIDTH - 8
                && isHovering(STATUS_X, STATUS_Y, STATUS_WIDTH, STATUS_HEIGHT, mouseX, mouseY)) {
            return List.of(view.status().text());
        }
        return List.of();
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        List<Component> tooltip = new ArrayList<>(super.getTooltipFromContainerItem(stack));
        int slot = hoveredSlot == null ? -1 : hoveredSlot.index;
        int position = SearedCasterMenu.rackPosition(slot);
        int input = slot - SearedCasterMenu.INPUT_START;
        if (position >= 0) {
            tooltip.add(hint(position == view().defaultPosition() ? "is_default" : "make_default"));
            tooltip.add(hint("take_cast"));
        } else if (input >= 0 && input < view().targets().size() && view().target(input).isFixed()) {
            CastTarget target = view().target(input);
            tooltip.add(Component.translatable(KEY_PREFIX + "ordered_with",
                    target.isBasin() ? translate("basin") : target.cast().getName(target.cast().getDefaultInstance())).withStyle(ChatFormatting.GRAY));
        }
        return tooltip;
    }

    private List<Component> fluidTooltip(CasterView view, int index) {
        List<Component> tooltip = new ArrayList<>();
        if (index < 0) {
            tooltip.add(translate(view.fromTank() ? "tank" : "leftovers").withStyle(ChatFormatting.WHITE));
            if (!view.fromTank()) {
                tooltip.add(hint("leftovers.hint"));
            }
            return tooltip;
        }
        FluidStack fluid = view.fluids().get(index);
        tooltip.add(fluid.getHoverName().copy().withStyle(ChatFormatting.WHITE));
        SmelteryScreen.addAmount(tooltip, fluid.getAmount(), Minecraft.getInstance().hasShiftDown(),
                SmelteryScreen.gemValue(level(), fluid), SmelteryScreen.ingotValue(level(), fluid));
        if (view.fromTank() && index != view.picked()) {
            tooltip.add(hint("pick_fluid"));
        }
        return tooltip;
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

    private Level level() {
        return minecraft == null ? null : minecraft.level;
    }

    private static MutableComponent translate(String key) {
        return Component.translatable(KEY_PREFIX + key);
    }

    private static Component hint(String key) {
        return translate(key).withStyle(ChatFormatting.GRAY);
    }

    /** One of the two source buttons: pressed in while its source is the one in use, dull where it can't be. */
    private final class SourceButton extends AbstractButton {
        private final int id;
        private final BooleanSupplier selected;
        private final BooleanSupplier usable;

        private SourceButton(int y, String key, int id, BooleanSupplier selected, BooleanSupplier usable) {
            super(leftPos + BUTTON_X, topPos + y, BUTTON_WIDTH, BUTTON_HEIGHT, translate(key));
            this.id = id;
            this.selected = selected;
            this.usable = usable;
        }

        @Override
        public void onPress(InputWithModifiers input) {
            press(id);
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            active = usable.getAsBoolean();
            int face = !active ? 228 : selected.getAsBoolean() ? 214 : 200;
            graphics.blit(RenderPipelines.GUI_TEXTURED, SHEET, getX(), getY(), 0, face, width, height, SHEET_SIZE, SHEET_SIZE);
            int color = !active ? 0xFF969696 : isHoveredOrFocused() ? 0xFFFFFFA0 : 0xFFFFFFFF;
            graphics.centeredText(font, getMessage(), getX() + width / 2, getY() + 3, color);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    @SubscribeEvent
    static void registerScreen(RegisterMenuScreensEvent event) {
        event.register(ForgeweaveMenus.SEARED_CASTER.get(), SearedCasterScreen::new);
    }
}
