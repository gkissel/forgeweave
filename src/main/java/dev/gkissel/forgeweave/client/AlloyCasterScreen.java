package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.fluids.FluidStack;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.caster.Alloy;
import dev.gkissel.forgeweave.caster.AlloyView;
import dev.gkissel.forgeweave.caster.CasterView;
import dev.gkissel.forgeweave.menu.AlloyCasterMenu;
import dev.gkissel.forgeweave.menu.CasterMenu;
import dev.gkissel.forgeweave.menu.ForgeweaveMenus;
import dev.gkissel.forgeweave.recipe.AlloyRecipe;

/**
 * The Alloy Caster's screen: three tanks, the alloy with an arrow on each side, and its recipe.
 *
 * <p>Name, recipe and tanks show the alloy being made. While an order makes another one than the picked,
 * its name is green, and pointing at the name or an arrow shows the picked one in gold instead.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class AlloyCasterScreen extends CasterScreen<AlloyCasterMenu> {
    private static final ResourceLocation PANEL =
            ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "textures/gui/alloy_caster.png");

    private static final int TANK_WIDTH = 16;
    private static final int TANK_STEP = 18;
    private static final int MARK_COLOR = 0xFF8C1414;
    private static final int PICKER_X = 84;
    private static final int PICKER_Y = 39;
    private static final int PICKER_WIDTH = 85;
    private static final int ARROW_SIZE = 14;
    private static final int NAME_X = PICKER_X + ARROW_SIZE + 2;
    private static final int NAME_RIGHT = PICKER_X + PICKER_WIDTH - ARROW_SIZE - 2;
    private static final int RECIPE_Y = 58;
    private static final int DROP_SIZE = 7;
    private static final int DROP_BORDER = 0xFF282828;
    private static final int ORDER_COLOR = 0xFF7BFF7B;
    private static final String KEY = "gui.forgeweave.alloy_caster.";

    public AlloyCasterScreen(AlloyCasterMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, PANEL);
    }

    @Override
    protected void init() {
        super.init();
        addRenderableWidget(new ArrowButton(PICKER_X, "<", "previous", AlloyCasterMenu.PREVIOUS_ALLOY_BUTTON));
        addRenderableWidget(new ArrowButton(PICKER_X + PICKER_WIDTH - ARROW_SIZE, ">", "next", AlloyCasterMenu.NEXT_ALLOY_BUTTON));
    }

    @Nullable
    private AlloyRecipe recipe(ResourceLocation id) {
        return level() == null ? null : level().registryAccess().registryOrThrow(AlloyRecipe.REGISTRY).get(id);
    }

    private boolean isPicking(double mouseX, double mouseY) {
        return isHovering(PICKER_X, PICKER_Y, PICKER_WIDTH, ARROW_SIZE, mouseX, mouseY);
    }

    @Override
    void renderOwn(GuiGraphics graphics, CasterView view, int mouseX, int mouseY) {
        AlloyView alloy = view.alloy();
        AlloyRecipe active = recipe(alloy.active());
        if (active == null) {
            return;
        }
        for (int tank = 0; tank < Math.min(alloy.tanks().size(), active.inputs().size()); tank++) {
            int full = Math.max(alloy.capacity(), alloy.tanks().get(tank));
            int height = (int) (((long) alloy.tanks().get(tank) * GAUGE_HEIGHT + full - 1) / full);
            SmelteryScreen.renderFluid(graphics, active.inputs().get(tank), leftPos + FLUID_X + tank * TANK_STEP,
                    topPos + GAUGE_Y + GAUGE_HEIGHT - height, TANK_WIDTH, height);
        }
        for (int tank = 0; tank < Alloy.TANKS; tank++) {
            int x = leftPos + FLUID_X + tank * TANK_STEP;
            for (int quarter = 1; quarter < 4; quarter++) {
                int y = topPos + GAUGE_Y - 1 + quarter * GAUGE_HEIGHT / 4;
                graphics.fill(x, y, x + (quarter == 2 ? 6 : 4), y + 1, MARK_COLOR);
            }
        }
        if (view.progress() > 0) {
            SmelteryScreen.renderFluid(graphics, active.result(), leftPos + BATCH_X, topPos + LINE_Y, 16, 16);
        }

        boolean ordered = !alloy.active().equals(alloy.picked()) && !isPicking(mouseX, mouseY);
        AlloyRecipe named = ordered ? active : recipe(alloy.picked());
        if (named != null) {
            ArrowButton.scroll(graphics, this, Alloy.name(named.result().getFluid()), ordered ? ORDER_COLOR : DEFAULT_COLOR);
            renderRecipe(graphics, named);
        }
    }

    /** "1 [] + 1 []": the smallest whole parts of each fluid. */
    private void renderRecipe(GuiGraphics graphics, AlloyRecipe recipe) {
        List<String> parts = parts(recipe);
        int width = parts.stream().mapToInt(part -> font.width(part) + 1 + DROP_SIZE + 4).sum() + (parts.size() - 1) * 9;
        int x = leftPos + PICKER_X + (PICKER_WIDTH - width) / 2;
        int y = topPos + RECIPE_Y;
        for (int index = 0; index < parts.size(); index++) {
            if (index > 0) {
                graphics.drawString(font, "+", x + 1, y + 1, TEXT_COLOR, false);
                x += 9;
            }
            graphics.drawString(font, parts.get(index), x, y + 1, TEXT_COLOR, false);
            x += font.width(parts.get(index)) + 1;
            graphics.fill(x, y, x + DROP_SIZE + 2, y + DROP_SIZE + 2, DROP_BORDER);
            SmelteryScreen.renderFluid(graphics, recipe.inputs().get(index), x + 1, y + 1, DROP_SIZE, DROP_SIZE);
            x += DROP_SIZE + 4;
        }
    }

    private static List<String> parts(AlloyRecipe recipe) {
        int divisor = recipe.inputs().stream().mapToInt(FluidStack::getAmount).reduce(0, AlloyCasterScreen::gcd);
        return recipe.inputs().stream().map(fluid -> Integer.toString(fluid.getAmount() / divisor)).toList();
    }

    private static int gcd(int one, int other) {
        return other == 0 ? one : gcd(other, one % other);
    }

    @Override
    boolean clickOwn(double mouseX, double mouseY) {
        return false;
    }

    @Override
    List<Component> ownTooltip(CasterView view, int mouseX, int mouseY) {
        AlloyView alloy = view.alloy();
        AlloyRecipe active = recipe(alloy.active());
        if (active == null) {
            return List.of();
        }
        for (int tank = 0; tank < Alloy.TANKS; tank++) {
            if (isHovering(FLUID_X + tank * TANK_STEP, GAUGE_Y, TANK_WIDTH, GAUGE_HEIGHT, mouseX, mouseY)) {
                return tankTooltip(view, active, tank);
            }
        }
        if (view.progress() > 0 && isHovering(BATCH_X, LINE_Y, 16, 16, mouseX, mouseY)) {
            return List.of(active.result().getHoverName());
        }
        boolean picking = isPicking(mouseX, mouseY);
        AlloyRecipe named = picking ? recipe(alloy.picked()) : active;
        if (named == null || !picking && !isHovering(PICKER_X, RECIPE_Y, PICKER_WIDTH, DROP_SIZE + 2, mouseX, mouseY)) {
            return List.of();
        }
        List<Component> tooltip = new ArrayList<>();
        tooltip.add(Alloy.name(named.result().getFluid()).copy().withStyle(ChatFormatting.WHITE));
        List<String> parts = parts(named);
        for (int index = 0; index < parts.size(); index++) {
            tooltip.add(Component.translatable(KEY + "part", parts.get(index), named.inputs().get(index).getHoverName())
                    .withStyle(ChatFormatting.GRAY));
        }
        if (picking) {
            tooltip.add(Component.translatable(KEY + "picked").withStyle(ChatFormatting.GRAY));
        }
        return tooltip;
    }

    /** The fluid of one tank, and under it what the Caster holds beside this alloy. */
    private List<Component> tankTooltip(CasterView view, AlloyRecipe active, int tank) {
        List<Component> tooltip = new ArrayList<>();
        if (tank >= view.alloy().tanks().size() || tank >= active.inputs().size()) {
            tooltip.add(Component.translatable(KEY + "unused").withStyle(ChatFormatting.WHITE));
        } else {
            int amount = view.alloy().tanks().get(tank);
            tooltip.add(active.inputs().get(tank).getHoverName().copy().withStyle(ChatFormatting.WHITE));
            if (amount == 0) {
                tooltip.add(Component.translatable(KEY + "empty").withStyle(ChatFormatting.GRAY));
            } else {
                addAmount(tooltip, active.inputs().get(tank).copyWithAmount(amount));
            }
        }
        if (!view.fluids().isEmpty()) {
            tooltip.add(translate("leftovers").withStyle(ChatFormatting.WHITE));
            view.fluids().forEach(fluid -> tooltip.add(Component.translatable("waila.forgeweave.seared_caster.tank",
                    fluid.getHoverName(), fluid.getAmount()).withStyle(ChatFormatting.GRAY)));
        }
        return tooltip;
    }

    private void addAmount(List<Component> tooltip, FluidStack fluid) {
        SmelteryScreen.addAmount(tooltip, fluid.getAmount(), Screen.hasShiftDown(),
                SmelteryScreen.gemValue(level(), fluid), SmelteryScreen.ingotValue(level(), fluid));
    }

    /** One of the two arrows beside the alloy's name. */
    private final class ArrowButton extends AbstractButton {
        private final String arrow;
        private final int id;

        private ArrowButton(int x, String arrow, String key, int id) {
            super(leftPos + x, topPos + PICKER_Y, ARROW_SIZE, ARROW_SIZE, Component.translatable(KEY + key));
            this.arrow = arrow;
            this.id = id;
        }

        @Override
        public void onPress() {
            press(id);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            graphics.blit(PANEL, getX(), getY(), CasterMenu.PANEL_WIDTH, isHoveredOrFocused() ? ARROW_SIZE : 0, width, height);
            graphics.drawCenteredString(font, arrow, getX() + width / 2 + 1, getY() + 3, isHoveredOrFocused() ? 0xFFFFA0 : 0xFFFFFF);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }

        /** Vanilla's scrolling button text, which only a widget may use, for a name wider than its field. */
        private static void scroll(GuiGraphics graphics, AlloyCasterScreen screen, Component name, int color) {
            renderScrollingString(graphics, screen.font, name, screen.leftPos + NAME_X, screen.topPos + PICKER_Y,
                    screen.leftPos + NAME_RIGHT, screen.topPos + PICKER_Y + ARROW_SIZE + 1, color);
        }
    }

    @SubscribeEvent
    static void registerScreen(RegisterMenuScreensEvent event) {
        event.register(ForgeweaveMenus.ALLOY_CASTER.get(), AlloyCasterScreen::new);
    }
}
