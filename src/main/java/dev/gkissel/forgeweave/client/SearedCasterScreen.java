package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.fluids.FluidStack;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.caster.CasterView;
import dev.gkissel.forgeweave.menu.ForgeweaveMenus;
import dev.gkissel.forgeweave.menu.SearedCasterMenu;

/** The seared Caster's screen: one fluid gauge, what is melting and the two source buttons. */
@EventBusSubscriber(modid = Forgeweave.MODID, value = Dist.CLIENT)
public class SearedCasterScreen extends CasterScreen<SearedCasterMenu> {
    private static final int FLUID_WIDTH = 52;
    private static final int BUTTON_X = 84;
    private static final int OWN_INPUT_Y = 40;
    private static final int FROM_TANK_Y = 56;
    private static final int BUTTON_WIDTH = 85;
    private static final int BUTTON_HEIGHT = 14;
    private static final int PICKED_COLOR = 0xFFFFFFFF;

    public SearedCasterScreen(SearedCasterMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, SHEET);
    }

    @Override
    protected void init() {
        super.init();
        addRenderableWidget(new SourceButton(OWN_INPUT_Y, "own_input", SearedCasterMenu.OWN_INPUT_BUTTON,
                () -> !view().fromTank(), () -> view().canUseInput()));
        addRenderableWidget(new SourceButton(FROM_TANK_Y, "from_tank", SearedCasterMenu.FROM_TANK_BUTTON,
                () -> view().fromTank(), () -> view().canUseTank()));
    }

    @Override
    void renderOwn(GuiGraphicsExtractor graphics, CasterView view, int mouseX, int mouseY) {
        renderFluids(graphics, view);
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

    private int hoveredFluid(double mouseX, double mouseY) {
        return isHovering(FLUID_X, GAUGE_Y, FLUID_WIDTH, GAUGE_HEIGHT, mouseX, mouseY)
                ? SmelteryScreen.fluidAt(view().fluids(), capacity(view()), GAUGE_HEIGHT, (int) mouseY - topPos - GAUGE_Y)
                : -1;
    }

    @Override
    boolean clickOwn(double mouseX, double mouseY) {
        int fluid = hoveredFluid(mouseX, mouseY);
        if (fluid < 0 || !view().fromTank()) {
            return false;
        }
        press(SearedCasterMenu.PICK_FLUID_BUTTON + fluid);
        return true;
    }

    @Override
    List<Component> ownTooltip(CasterView view, int mouseX, int mouseY) {
        if (isHovering(FLUID_X, GAUGE_Y, FLUID_WIDTH, GAUGE_HEIGHT, mouseX, mouseY)) {
            return fluidTooltip(view, hoveredFluid(mouseX, mouseY));
        }
        if (!view.batch().isEmpty() && isHovering(BATCH_X, LINE_Y, 16, 16, mouseX, mouseY)) {
            return List.of(view.batch().getHoverName());
        }
        return List.of();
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
