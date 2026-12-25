package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.fluids.FluidStack;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.AlloyCasterBlockEntity;
import dev.gkissel.forgeweave.caster.CasterHubView;
import dev.gkissel.forgeweave.caster.CasterStatus;
import dev.gkissel.forgeweave.caster.CasterView;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.menu.CasterHubMenu;
import dev.gkissel.forgeweave.menu.ForgeweaveMenus;

/**
 * The Caster Hub's screen (issue #986): a list with a row for every Caster, how to share the work, the
 * casts there are and how many orders wait. Clicking a row opens that Caster.
 *
 * <p>The sheet is original art from {@code scripts/generate_seared_caster_textures.py}, which draws every
 * frame at the coordinates used here.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, value = Dist.CLIENT)
public class CasterHubScreen extends AbstractContainerScreen<CasterHubMenu> implements StationExtraAreas {
    private static final Identifier SHEET =
            Identifier.fromNamespaceAndPath(Forgeweave.MODID, "textures/gui/caster_hub.png");
    private static final int SHEET_SIZE = 256;
    private static final int PANEL_WIDTH = 176;
    private static final int PANEL_HEIGHT = 208;

    private static final int ROWS = 5;
    private static final int LIST_X = 7;
    private static final int LIST_Y = 17;
    private static final int ROW_WIDTH = 154;
    private static final int ROW_HEIGHT = 22;
    private static final int ROW_STEP = 23;
    private static final int ROW_V = 208;
    private static final int ICON_X = 3;
    private static final int SHOWN_X = 135;
    private static final int TEXT_X = 23;
    private static final int TEXT_WIDTH = 110;
    private static final int BAR_Y = 15;
    private static final int BAR_WIDTH = 108;

    private static final int SCROLL_X = 164;
    private static final int SCROLL_Y = 18;
    private static final int SCROLL_WIDTH = 4;
    private static final int SCROLL_HEIGHT = 112;

    private static final int SHARE_Y = 139;
    private static final int BUTTON_Y = 135;
    private static final int BUTTON_HEIGHT = 14;
    private static final int CASTS_LABEL_Y = 153;
    private static final int CASTS_X = 8;
    private static final int CASTS_Y = 164;
    private static final int CAST_SLOTS = 9;
    private static final int STATUS_X = 11;
    private static final int STATUS_Y = 188;
    private static final int STATUS_WIDTH = 154;
    private static final int SETTINGS_RIGHT = -1;
    private static final int SETTINGS_Y = 11;

    private static final int TEXT_COLOR = 0xFF404040;
    private static final int DIM_COLOR = 0xFF6E6E6E;
    private static final int BAR_BACK = 0xFF373737;
    private static final int THUMB = 0xFFAAAAAA;
    private static final String KEY = "gui.forgeweave.caster_hub.";

    private final SideSettingsPanel sides =
            new SideSettingsPanel(() -> view().sides(), button -> press(CasterHubMenu.SIDES_BUTTON + button));
    /** The first row in sight. */
    private int scroll;
    private boolean scrolling;

    public CasterHubScreen(CasterHubMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, PANEL_WIDTH, PANEL_HEIGHT);
        titleLabelY = 6;
    }

    @Override
    protected void init() {
        super.init();
        sides.place(leftPos + SETTINGS_RIGHT, topPos + SETTINGS_Y);
        addRenderableWidget(new ShareButton(69, 46, 0, "evenly", CasterHubMenu.EVENLY_BUTTON, false));
        addRenderableWidget(new ShareButton(115, 54, 28, "fill_first", CasterHubMenu.FILL_FIRST_BUTTON, true));
    }

    private CasterHubView view() {
        return menu.view();
    }

    private void press(int button) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
        }
    }

    private int lastScroll() {
        return Math.max(0, view().rows().size() - ROWS);
    }

    /* Drawing */

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        scroll = Math.min(scroll, lastScroll()); // Casters can go while the screen is open
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        sides.render(graphics, mouseX, mouseY);
        List<Component> tooltip = tooltipAt(mouseX, mouseY);
        if (!tooltip.isEmpty()) {
            graphics.setComponentTooltipForNextFrame(font, tooltip, mouseX, mouseY);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        graphics.blit(RenderPipelines.GUI_TEXTURED, SHEET, leftPos, topPos, 0, 0, imageWidth, imageHeight, SHEET_SIZE, SHEET_SIZE);
        List<CasterHubView.Row> rows = view().rows();
        int hovered = rowAt(mouseX, mouseY);
        for (int line = 0; line < ROWS && scroll + line < rows.size(); line++) {
            renderRow(graphics, rows.get(scroll + line), leftPos + LIST_X, topPos + LIST_Y + line * ROW_STEP, hovered == scroll + line);
        }
        int thumb = thumbHeight();
        int thumbY = topPos + SCROLL_Y + (lastScroll() == 0 ? 0 : (SCROLL_HEIGHT - thumb) * scroll / lastScroll());
        graphics.fill(leftPos + SCROLL_X, thumbY, leftPos + SCROLL_X + SCROLL_WIDTH, thumbY + thumb, THUMB);

        List<ItemStack> casts = view().casts();
        for (int slot = 0; slot < CAST_SLOTS && slot < casts.size(); slot++) {
            int x = leftPos + CASTS_X + slot * 18;
            if (slot == CAST_SLOTS - 1 && casts.size() > CAST_SLOTS) {
                graphics.centeredText(font, "+" + (casts.size() - slot), x + 8, topPos + CASTS_Y + 4, 0xFFFFFFFF);
            } else {
                renderShown(graphics, casts.get(slot), x, topPos + CASTS_Y);
            }
        }
    }

    private int thumbHeight() {
        int rows = Math.max(ROWS, view().rows().size());
        return Math.max(8, SCROLL_HEIGHT * ROWS / rows);
    }

    private void renderRow(GuiGraphicsExtractor graphics, CasterHubView.Row row, int x, int y, boolean hovered) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, SHEET, x, y, 0, hovered ? ROW_V + ROW_HEIGHT : ROW_V,
                ROW_WIDTH, ROW_HEIGHT, SHEET_SIZE, SHEET_SIZE);
        renderFront(graphics, row, x + ICON_X, y + ICON_X);
        renderShown(graphics, row.shown(), x + SHOWN_X, y + ICON_X);
        CasterStatus.Level level = row.status().level();
        graphics.text(font, CasterScreen.shorten(font, text(row.status()), TEXT_WIDTH), x + TEXT_X, y + 4,
                level == CasterStatus.Level.IDLE ? DIM_COLOR : TEXT_COLOR, false);
        graphics.fill(x + TEXT_X, y + BAR_Y, x + TEXT_X + BAR_WIDTH, y + BAR_Y + 4, BAR_BACK);
        // Something finished that waits for room shows a full bar, whether or not a batch is behind it.
        int progress = level == CasterStatus.Level.WAITING && row.progress() == 0 ? CasterView.FULL : row.progress();
        graphics.fill(x + TEXT_X + 1, y + BAR_Y + 1, x + TEXT_X + 1 + (BAR_WIDTH - 2) * progress / CasterView.FULL, y + BAR_Y + 3,
                barColor(level));
    }

    private static int barColor(CasterStatus.Level level) {
        return switch (level) {
            case WORKING, IDLE -> 0xFF28C83C;
            case WAITING -> 0xFFEDA21C;
            case STOPPED -> 0xFFDC3C32;
        };
    }

    /** "36 x Cobalt Ingot" while it casts, or why it doesn't. */
    private static Component text(CasterStatus status) {
        return status.product().equals(Component.empty()) ? status.text() : status.product();
    }

    /** The Caster's front as it looks in the wall, with an Alloy Caster's fluids where the client knows them. */
    private void renderFront(GuiGraphicsExtractor graphics, CasterHubView.Row row, int x, int y) {
        List<TextureAtlasSprite> layers = SideSettingsPanel.frontLayers(row.block());
        for (int layer = layers.size() - 1; layer >= 0; layer--) {
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, layers.get(layer), x, y, 16, 16);
            if (layer == 1 && minecraft != null && minecraft.level != null
                    && minecraft.level.getBlockEntity(row.pos()) instanceof AlloyCasterBlockEntity caster) {
                AlloyCasterBlockEntityRenderer.fill(caster.look(), (fluid, left, top, width, height, brightness) ->
                        SmelteryScreen.renderFluid(graphics, new FluidStack(fluid, 1), x + left, y + top, width, height));
            }
        }
    }

    /** An item, except that the basin shows its flat side as it does on a Caster's rack. */
    private static void renderShown(GuiGraphicsExtractor graphics, ItemStack stack, int x, int y) {
        if (stack.is(ForgeweaveItems.CASTING_BASIN.get())) {
            CasterScreen.basin(graphics, x, y);
        } else {
            graphics.item(stack, x, y);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        CasterHubView view = view();
        graphics.text(font, title, titleLabelX, titleLabelY, TEXT_COLOR, false);
        int casters = view.rows().size();
        Component count = casters == 1 ? translate("one", view.busy()) : translate("count", casters, view.busy());
        graphics.text(font, count, 168 - font.width(count), titleLabelY, DIM_COLOR, false);
        graphics.text(font, translate("share"), CASTS_X, SHARE_Y, DIM_COLOR, false);
        graphics.text(font, translate("casts"), CASTS_X, CASTS_LABEL_Y, DIM_COLOR, false);
        graphics.text(font, CasterScreen.shorten(font, view.status().text(), STATUS_WIDTH), STATUS_X, STATUS_Y,
                ARGB.opaque(view.status().level().color()), false);
    }

    /* The mouse */

    /** The number of the Caster under the mouse, or -1. */
    private int rowAt(double mouseX, double mouseY) {
        for (int line = 0; line < ROWS && scroll + line < view().rows().size(); line++) {
            if (!sides.covers(mouseX, mouseY)
                    && isHovering(LIST_X, LIST_Y + line * ROW_STEP, ROW_WIDTH, ROW_HEIGHT, mouseX, mouseY)) {
                return scroll + line;
            }
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (sides.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        int row = rowAt(mouseX, mouseY);
        if (button == 0 && row >= 0) {
            if (view().rows().get(row).inReach() && minecraft != null) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                press(CasterHubMenu.OPEN_BUTTON + row);
            }
            return true;
        }
        if (button == 0 && isHovering(SCROLL_X, SCROLL_Y, SCROLL_WIDTH, SCROLL_HEIGHT, mouseX, mouseY)) {
            scrolling = true;
            scrollTo(mouseY);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (scrolling) {
            scrollTo(event.y());
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        scrolling = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Mth.clamp(scroll - (int) Math.signum(scrollY), 0, lastScroll());
        return true;
    }

    private void scrollTo(double mouseY) {
        double free = SCROLL_HEIGHT - thumbHeight();
        double at = mouseY - topPos - SCROLL_Y - thumbHeight() / 2.0;
        scroll = free <= 0 ? 0 : Mth.clamp((int) Math.round(at / free * lastScroll()), 0, lastScroll());
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return super.hasClickedOutside(mouseX, mouseY, left, top) && !sides.covers(mouseX, mouseY);
    }

    @Override
    public List<Rect2i> extraGuiAreas() {
        return List.of(sides.area());
    }

    /* Tooltips */

    private List<Component> tooltipAt(int mouseX, int mouseY) {
        CasterHubView view = view();
        if (sides.covers(mouseX, mouseY)) {
            return sides.tooltip(mouseX, mouseY);
        }
        int row = rowAt(mouseX, mouseY);
        if (row >= 0) {
            CasterHubView.Row caster = view.rows().get(row);
            return List.of(caster.block().getBlock().getName(), caster.status().text().copy().withStyle(ChatFormatting.GRAY),
                    caster.inReach() ? translate("open").withStyle(ChatFormatting.YELLOW)
                            : translate("too_far").withStyle(ChatFormatting.RED));
        }
        for (int slot = 0; slot < CAST_SLOTS && slot < view.casts().size(); slot++) {
            if (isHovering(CASTS_X + slot * 18, CASTS_Y, 16, 16, mouseX, mouseY)) {
                boolean last = slot == CAST_SLOTS - 1;
                List<Component> names = new ArrayList<>();
                view.casts().subList(slot, last ? view.casts().size() : slot + 1).forEach(cast -> names.add(cast.getHoverName()));
                return names;
            }
        }
        return children().stream().filter(child -> child instanceof ShareButton button && button.isHovered())
                .map(child -> ((ShareButton) child).hint()).findFirst().map(List::of).orElse(List.of());
    }

    private static MutableComponent translate(String key, Object... args) {
        return Component.translatable(KEY + key, args);
    }

    /** One of the two buttons beside "Share work", pressed in while its way is the one in use. */
    private final class ShareButton extends AbstractButton {
        private final int face;
        private final String key;
        private final int id;
        private final boolean fillsFirst;

        private ShareButton(int x, int width, int face, String key, int id, boolean fillsFirst) {
            super(leftPos + x, topPos + BUTTON_Y, width, BUTTON_HEIGHT, translate(key));
            this.face = face;
            this.key = key;
            this.id = id;
            this.fillsFirst = fillsFirst;
        }

        private Component hint() {
            return translate(key + ".hint");
        }

        @Override
        public void onPress(InputWithModifiers input) {
            press(id);
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, SHEET, getX(), getY(), PANEL_WIDTH,
                    view().fillFirst() == fillsFirst ? face + BUTTON_HEIGHT : face, width, height, SHEET_SIZE, SHEET_SIZE);
            graphics.centeredText(font, getMessage(), getX() + width / 2, getY() + 3, isHoveredOrFocused() ? 0xFFFFFFA0 : 0xFFFFFFFF);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    @SubscribeEvent
    static void registerScreen(RegisterMenuScreensEvent event) {
        event.register(ForgeweaveMenus.CASTER_HUB.get(), CasterHubScreen::new);
    }
}
