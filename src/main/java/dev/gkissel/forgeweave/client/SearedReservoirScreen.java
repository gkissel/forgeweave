package dev.gkissel.forgeweave.client;


import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.Level;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.fluids.FluidStack;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.menu.ForgeweaveMenus;
import dev.gkissel.forgeweave.menu.SearedReservoirMenu;

/**
 * The seared reservoir's GUI (parity audit T44, issue #475), ported from upstream 1.12's
 * {@code GuiTinkerTank} (NOTICE.md).
 *
 * <p>Every coordinate is upstream's, so the derived background lines up pixel for pixel: a
 * {@value #BASE_WIDTH}x{@value #BASE_HEIGHT} panel, one {@value #TANK_WIDTH}x{@value #TANK_HEIGHT}
 * fluid column at {@code (8, 16)} with the scale overlay from sheet region {@code (122, 0)} drawn
 * over it, and the container name at {@code (8, 6)}. There are no slots and no player inventory --
 * upstream's {@code ContainerTinkerTank} has neither -- so this is the fluid column and nothing
 * else.
 *
 * <p>The column's maths, tooltip cascade and click-to-drain round trip are {@link SmelteryScreen}'s,
 * shared rather than re-derived: upstream shares them too, through {@code GuiUtil} and
 * {@code SmelteryTankRenderer}, and reuses its own {@code gui.smeltery.*} tooltip keys for this
 * screen for the same reason.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, value = Dist.CLIENT)
public class SearedReservoirScreen extends AbstractContainerScreen<SearedReservoirMenu> {
    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(Forgeweave.MODID, "textures/derived/gui/seared_reservoir.png");
    private static final int SHEET = 256;

    /** Upstream {@code GuiTinkerTank}'s {@code xSize}/{@code ySize}. */
    private static final int BASE_WIDTH = 122;
    private static final int BASE_HEIGHT = 130;

    /** Upstream's {@code scala} element: {@code new GuiElement(122, 0, 106, 106)} drawn at {@code (8, 16)}. */
    private static final int TANK_X = 8;
    private static final int TANK_Y = 16;
    private static final int TANK_WIDTH = 106;
    private static final int TANK_HEIGHT = 106;
    private static final int SCALA_U = 122;
    private static final int SCALA_V = 0;

    private static final String KEY_PREFIX = "gui.forgeweave.smeltery.";

    public SearedReservoirScreen(SearedReservoirMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, BASE_WIDTH, BASE_HEIGHT);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight, SHEET, SHEET);
        renderTank(graphics);
        // The scale overlay goes on top of the fluids, exactly as upstream draws it in its
        // foreground layer after the background layer has painted the liquids.
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, leftPos + TANK_X, topPos + TANK_Y, SCALA_U, SCALA_V, TANK_WIDTH, TANK_HEIGHT, SHEET, SHEET);
    }

    /** Upstream's {@code drawContainerName} at {@code (8, 6)}; there is no inventory label to draw. */
    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(font, title, 8, 6, 0xFF404040, false);
    }


    private void renderTank(GuiGraphicsExtractor graphics) {
        List<FluidStack> fluids = menu.fluids(level());
        int[] heights = SmelteryScreen.fluidHeights(fluids, capacity(fluids), TANK_HEIGHT);
        int bottom = topPos + TANK_Y + TANK_HEIGHT;
        for (int i = 0; i < heights.length; i++) {
            bottom -= heights[i];
            SmelteryScreen.renderFluid(graphics, fluids.get(i), leftPos + TANK_X, bottom, TANK_WIDTH, heights[i]);
        }
    }

    /** Upstream's {@code max(getFluidAmount(), getCapacity())}: one denominator for drawing, hovering and clicking. */
    private int capacity(List<FluidStack> fluids) {
        int amount = 0;
        for (FluidStack fluid : fluids) {
            amount += fluid.getAmount();
        }
        return Math.max(amount, menu.capacity(level()));
    }

    /** The index of the fluid band under the cursor, or {@code -1}. */
    private int hoveredFluid(double mouseX, double mouseY) {
        if (!isHovering(TANK_X, TANK_Y, TANK_WIDTH, TANK_HEIGHT, mouseX, mouseY)) {
            return -1;
        }
        List<FluidStack> fluids = menu.fluids(level());
        return SmelteryScreen.fluidAt(fluids, capacity(fluids), TANK_HEIGHT, (int) mouseY - topPos - TANK_Y);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractTooltip(graphics, mouseX, mouseY);
        if (isHovering(TANK_X, TANK_Y, TANK_WIDTH, TANK_HEIGHT, mouseX, mouseY)) {
            graphics.setComponentTooltipForNextFrame(font, tankTooltip(mouseX, mouseY), mouseX, mouseY);
        }
    }

    /** Upstream {@code GuiUtil#getTankTooltip}: the hovered fluid, or the capacity/free/used cascade. */
    private List<Component> tankTooltip(int mouseX, int mouseY) {
        List<FluidStack> fluids = menu.fluids(level());
        int hovered = hoveredFluid(mouseX, mouseY);
        List<Component> tooltip = new ArrayList<>();
        if (hovered >= 0) {
            FluidStack fluid = fluids.get(hovered);
            tooltip.add(fluid.getHoverName().copy().withStyle(ChatFormatting.WHITE));
            SmelteryScreen.addAmount(tooltip, fluid.getAmount(), Minecraft.getInstance().hasShiftDown(),
                    SmelteryScreen.gemValue(level(), fluid), SmelteryScreen.ingotValue(level(), fluid));
            return tooltip;
        }

        int used = 0;
        for (FluidStack fluid : fluids) {
            used += fluid.getAmount();
        }
        int capacity = menu.capacity(level());
        tooltip.add(translate("capacity").withStyle(ChatFormatting.WHITE));
        SmelteryScreen.addAmount(tooltip, capacity, Minecraft.getInstance().hasShiftDown(), 0);
        tooltip.add(translate("capacity_available"));
        SmelteryScreen.addAmount(tooltip, capacity - used, Minecraft.getInstance().hasShiftDown(), 0);
        tooltip.add(translate("capacity_used"));
        SmelteryScreen.addAmount(tooltip, used, Minecraft.getInstance().hasShiftDown(), 0);
        if (!Minecraft.getInstance().hasShiftDown()) {
            tooltip.add(Component.empty());
            tooltip.add(Component.translatable("tooltip.forgeweave.hold_shift").withStyle(ChatFormatting.GRAY));
        }
        return tooltip;
    }

    /** Clicking a band makes it the drain fluid; index 0 already is, so that click is not sent. */
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        // 26.3's SDL input backend: the left button is InputConstants.MOUSE_BUTTON_LEFT (1), not 0.
        int fluid = button == InputConstants.MOUSE_BUTTON_LEFT ? hoveredFluid(mouseX, mouseY) : -1;
        if (fluid > 0 && minecraft != null && minecraft.player != null && minecraft.gameMode != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, fluid);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    private Level level() {
        return minecraft == null ? null : minecraft.level;
    }

    @SubscribeEvent
    static void registerScreen(RegisterMenuScreensEvent event) {
        event.register(ForgeweaveMenus.SEARED_RESERVOIR.get(), SearedReservoirScreen::new);
    }

    private static net.minecraft.network.chat.MutableComponent translate(String key) {
        return Component.translatable(KEY_PREFIX + key);
    }
}
