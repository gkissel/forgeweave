package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.annotation.Nullable;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

import dev.gkissel.forgeweave.Forgeweave;
import net.neoforged.neoforge.network.PacketDistributor;

import dev.gkissel.forgeweave.item.BlueprintItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.material.MaterialDisplay;
import dev.gkissel.forgeweave.menu.FillBlueprintPayload;
import dev.gkissel.forgeweave.menu.ForgeweaveMenus;
import dev.gkissel.forgeweave.menu.RenameStationItemPayload;
import dev.gkissel.forgeweave.menu.StationMenu;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.menu.ToolStationTabs;
import dev.gkissel.forgeweave.menu.ToolStationTabs.Tab;
import dev.gkissel.forgeweave.planner.Blueprint;
import dev.gkissel.forgeweave.planner.BlueprintFill;
import dev.gkissel.forgeweave.tool.ToolArt;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolMaterials;

/**
 * The Tool Station's GUI, rebuilt to upstream 1.12's layout (issue #47). The background is now
 * upstream's {@code toolstation.png} copied whole rather than the flattened 176x166 crop issue #43
 * shipped, because every piece of chrome that crop removed is back in use: the rename field's
 * highlight strip, the translucent item cover over the big tool preview, and the slot
 * background/border sprites the dynamic slot positions are drawn with (NOTICE.md). Layout constants
 * below are upstream's own -- the panel is 176x174 (which is why {@link ToolStationMenu} puts the
 * player inventory 8px lower than a stock GUI) and the sidebar/info-panel geometry is {@code
 * GuiToolStation}'s. The output slot and the panel arrow beside it are the one pair that follows the
 * 1.20 branch instead, at the maintainer's request (issue #1043); see {@link ToolStationMenu#OUTPUT_X}.
 *
 * <p>Four things make up the parity work, all reading state the menu owns:
 *
 * <ul>
 *   <li><b>Sidebar.</b> One button per {@link ToolStationTabs.Tab} this block offers ({@link
 *       ToolStationMenu#visibleTabs}, issue #336: a Tool Station's column is the Tool Forge's minus
 *       the forge-only tier) -- repair first, then a tool each
 *       -- drawn from upstream's button sprites in {@code icons.png}, laid out with upstream's own
 *       {@code GuiSideButtons} grid rule (5 columns, 4px gaps, to the left of the panel). Clicking
 *       one takes the vanilla stonecutter path: local {@code clickMenuButton} for instant feedback,
 *       then the real server-bound button-click packet.
 *   <li><b>Slots.</b> Positions come from the menu, which rebuilds them from the synced tab; this
 *       class only draws the sprite under each one and, for empty slots, the ghost of the part that
 *       belongs there (the part's own item texture at 40% alpha, upstream's outline-render idea
 *       without upstream's runtime texture-stitching machinery).
 *   <li><b>Info panels.</b> Two stacked {@link InfoPanel}s to the right, exactly as upstream stacks
 *       its {@code toolInfo}/{@code traitInfo} pair (on the left there, right here per issue #47's
 *       brief). Contents follow upstream's three-way split in {@code GuiToolStation#updateDisplay}:
 *       an assembled tool shows its stats and materials plus its traits, an unbuilt tool tab shows
 *       the tool's description plus the components it needs, and the repair tab shows its own blurb.
 *   <li><b>Rename field.</b> Upstream's text field at its own coordinates. It sends
 *       {@link RenameStationItemPayload} on every edit and the server applies the name to the output
 *       stack, so nothing here decides what the crafted item is called. Since parity audit T11
 *       (issue #443) the server also echoes the text to the other players at that station, and
 *       {@link #containerTick} folds theirs back into this field. The typed text goes into this
 *       client's own menu first, as vanilla's anvil does, so that fold-back can never overwrite
 *       the typist (issue #597).
 * </ul>
 *
 * <p>{@link AbstractContainerScreen#render} does <em>not</em> call {@link #renderTooltip} on its
 * own (issue #43); that override now lives in {@link StationScreen}, shared by every station
 * screen, because copying it per screen let the same defect reappear in three later ones (issue
 * #75). The {@code renderTooltip} override below adds the sidebar buttons, which aren't slots.
 *
 * <p>When a neighboring block exposes an item handler ({@code ToolStationBlockEntity#findSideInventory},
 * issue #40's follow-up), its slots render via {@link SideInventoryPanel} on the station's
 * <em>left</em> edge, below the tool-tab column -- the same edge {@link CraftingStationScreen} and
 * {@link PartBuilderScreen} use, stacked under the tabs rather than beside them because that edge is
 * shared here. Issue #79 had put it right of the info panels instead; issue #88 is the playtest
 * report of what that cost, and {@link ToolStationMenu#SIDE_PANEL_X} carries the measurements.
 *
 * <p>This is also the Tool Forge's GUI (issue #152). Upstream's {@code GuiToolForge} is a
 * three-line {@code GuiToolStation} subclass whose whole content is a {@code metal()} call plus a
 * different buildable-tool set; here both blocks open the same {@link ToolStationMenu} type, so
 * there is one screen registration and the metal styling is picked per-instance from
 * {@link ToolStationMenu#isForge()} -- see {@link #panelStyle()}, {@link #beam} and
 * {@link #buttonV()}. Which tools each block can build is the menu's business, not the screen's.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ToolStationScreen extends StationScreen<ToolStationMenu> implements StationExtraAreas {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "textures/derived/gui/tool_station.png");
    static final ResourceLocation ICONS =
            ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "textures/derived/gui/station_icons.png");
    private static final int SHEET = 256;

    private static final int BASE_WIDTH = 176;
    private static final int BASE_HEIGHT = 174;

    // Regions of toolstation.png, from GuiToolStation's own GuiElement constants.
    private static final int COVER_U = 176;
    private static final int COVER_V = 18;
    private static final int COVER_W = 80;
    private static final int COVER_H = 64;
    private static final int SLOT_BACKGROUND_U = 176;
    private static final int SLOT_BORDER_U = 194;
    private static final int SLOT_SPRITE_V = 0;
    private static final int SLOT_SPRITE_SIZE = 18;
    private static final int TEXT_FIELD_U = 0;
    private static final int TEXT_FIELD_V = 210;
    private static final int TEXT_FIELD_W = 102;
    private static final int TEXT_FIELD_H = 12;
    private static final int BEAM_V = 180; // the wood-style beam; the metal one sits 7px below it
    /** Upstream {@code GuiToolStation#metal()}: {@code beamL/R/C.shift(0, beam.h)} (issue #152). */
    private static final int BEAM_METAL_V = BEAM_V + 7;
    private static final int BEAM_H = 7;
    private static final int BEAM_END_W = ToolStationSelection.BEAM_END_W;
    private static final int BEAM_CENTER_U = 2;
    private static final int BEAM_CENTER_W = 129;
    private static final int BEAM_RIGHT_U = 131;

    // Regions of icons.png. Buttons are Icons#ICON_Button and friends shifted to the wood style:
    // upstream's ICON_Button is (180, 216) and the wood style is that row shifted +18y, so v = 234.
    // Issue #75: this said 180 -- 54px too high, landing on a decorative plank tile with no button
    // bevel -- which is why the tab buttons rendered as flat wooden squares. Same constant was wrong
    // in StencilTableScreen; both are fixed together since both come from upstream's GuiSideButtons.
    static final int BUTTON_V = 234;
    /**
     * The Tool Forge's button row (issue #152). Upstream's three side-button styles are three rows of
     * {@code icons.png} 18px apart, and {@code GuiButtonsToolStation#metal()} picks the one between
     * the default and the wood row -- v 198 against {@code ICON_Button}'s own 216.
     */
    static final int BUTTON_METAL_V = 198;
    static final int BUTTON_IDLE_U = 180;
    static final int BUTTON_HOVER_U = 216;
    private static final int BUTTON_PRESSED_U = 144;
    private static final int ANVIL_U = 54;
    private static final int ANVIL_V = 0;
    /**
     * Issue #1081's two family icons, drawn where a plain build tab draws its tool's own layers:
     * one tab now stands for four armor pieces, so the button and the still-empty preview need a
     * glyph that means "armor" rather than any one piece of it.
     *
     * <p>{@link #ARMOR_ICON} is upstream 1.20's own {@code Patterns#PLATE_ARMOR}
     * ({@code textures/gui/tinker_pattern/plate_armor.png}, MIT, NOTICE.md) -- the icon its single
     * {@code plate_armor} station layout carries. {@link #PLATING_ICON} is its {@code Patterns#PLATING}
     * beside it, the generic plating outline its layout names for the slot the four platings share;
     * that is what an empty plating slot ghosts here, rather than singling one piece's plating out.
     *
     * <p>The heavy set has no upstream counterpart to take an icon from, so its button draws its own
     * chestplate, the way every tool's button draws the tool.
     */
    private static final ResourceLocation ARMOR_ICON =
            ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "textures/derived/gui/armor_button.png");
    private static final ResourceLocation PLATING_ICON =
            ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "textures/derived/gui/plating_slot.png");
    /**
     * Upstream's repair-slot glyphs, in its own order: {@code Icons.ICON_Pickaxe}, {@code ICON_Dust},
     * {@code ICON_Lapis}, {@code ICON_Ingot}, {@code ICON_Gem}, {@code ICON_Quartz}
     * ({@code GuiToolStation#drawRepairSlotIcon} pairs them with {@code GuiButtonRepair}'s positions,
     * one per active slot). Issue #154 added the 4th and 5th along with the extra reagent slots
     * embossing needs; issue #248 added the 6th with the fifth free slot the four-reagent parity
     * cost fills.
     */
    private static final int[] REPAIR_ICON_U = {0, 18, 36, 54, 72, 90};
    private static final int REPAIR_ICON_V = 234;

    /**
     * The layers of a tool's item model, and the fixed colours upstream tints them with when it
     * renders a tool purely as a picture: {@code ClientProxy.RenderMaterials}' {@code MaterialGUI}
     * entries, which is what {@code TinkersItem#buildItemForRenderingInGui} feeds
     * {@code GuiToolStation}'s preview and {@code GuiButtonItem}'s icons. The preview deliberately
     * ignores what is actually in the slots, exactly as upstream's does.
     *
     * <p>Keyed on the part's role rather than on its slot index, for the same reason
     * {@link ToolArt#layers} is: a four-part tool's slot 2 is a second head, and a three-part one's
     * is the binding, so an index would tint the battleaxe's front head binding-blue (issue #159).
     */
    static final Map<ToolConstants.Role, Integer> TOOL_LAYER_COLORS = new EnumMap<>(Map.ofEntries(
            Map.entry(ToolConstants.Role.HANDLE, 0x684E1E),
            Map.entry(ToolConstants.Role.HEAD, 0xC1C1C1),
            Map.entry(ToolConstants.Role.EXTRA, 0x2376DD),
            // M3.5 #394, BowCore#getMaterialForPartForGuiRendering: the first limb is RenderMaterials[0]
            // (the handle brown), the string RenderMaterialString (0xffffff). ponytail: upstream paints
            // the second limb RenderMaterials[2] (binding blue); this map is per role, so both limbs
            // take the brown -- a per-occurrence colour if the preview ever needs to tell them apart.
            Map.entry(ToolConstants.Role.LIMB, 0x684E1E),
            Map.entry(ToolConstants.Role.BOWSTRING, 0xFFFFFF),
            // #395: the crossbow's body is its slot 0, so RenderMaterials[0] -- the same brown.
            Map.entry(ToolConstants.Role.CROSSBOW_BODY, 0x684E1E),
            // #448: a shuriken blade is a head as far as the preview is concerned.
            Map.entry(ToolConstants.Role.SHURIKEN_BLADE, 0xC1C1C1),
            // #653/#669: upstream's Arrow never overrides getMaterialForPartForGuiRendering, so its
            // preview takes TinkersItem's default RenderMaterials[index] by slot -- shaft (slot 0)
            // the handle brown, arrow head (slot 1) the head grey, fletching (slot 2) the binding
            // blue.
            Map.entry(ToolConstants.Role.SHAFT, 0x684E1E),
            Map.entry(ToolConstants.Role.ARROW_HEAD, 0xC1C1C1),
            Map.entry(ToolConstants.Role.FLETCHING, 0x2376DD),
            // #678/#679: armor tab previews -- the plating a head grey, the maille a handle brown,
            // over the piece's own maille/plating layers (ToolArt#layers).
            Map.entry(ToolConstants.Role.PLATING, 0xC1C1C1),
            Map.entry(ToolConstants.Role.MAILLE, 0x684E1E)));

    private static final int BUTTON_SIZE = ToolStationSelection.BUTTON_SIZE;
    /**
     * The sidebar's buttons, on one page where the window has room for them all ({@link
     * ToolStationSelection#fit}). Otherwise they get upstream 1.20's pages (issue #733, {@code
     * SideButtonsWidgetPaged}, NOTICE.md) with a previous/next arrow pair. Upstream draws the
     * arrows as plain vanilla buttons above the grid; here the beam owns that strip, so they sit in
     * the row under the last grid row, previous under the first column and next under the last, which
     * is where upstream's own {@code setButtonPositions} puts them horizontally.
     *
     * <p>Refitted to the window in {@link #init}.
     */
    private ToolStationSelection grid = ToolStationSelection.paged(1, 1, 1, slot -> false);

    /**
     * Upstream {@code GuiToolStation#initGui}: {@code buttons.xOffset = -2}, {@code toolInfo.xOffset
     * = 2}, {@code toolInfo.yOffset = beamC.h + panelDecorationL.h} (7 + 4), {@code traitInfo.yOffset
     * = toolInfo.yOffset + toolInfo.ySize + 4}. This is the one station upstream gives module offsets
     * to -- see {@link PartBuilderScreen}/{@link StencilTableScreen}, which get none (issue #79).
     */
    private static final int PANEL_GAP = ToolStationSelection.PANEL_GAP;
    private static final int PANEL_TOP = 11;
    private static final int PANEL_SPACING = 4;
    /**
     * Upstream's {@code wood()} call in {@code GuiToolStation}'s constructor, and the {@code metal()}
     * call {@code GuiToolForge}'s constructor replaces it with (issue #152). That one-line override is
     * the entire difference between the two screens upstream, which is why the Tool Forge has no
     * screen class here either: both blocks open the same {@link ToolStationMenu} type, so there is
     * only one screen to register and it reads {@link ToolStationMenu#isForge()} for its style.
     */
    InfoPanel.Style panelStyle() {
        return menu.isForge() ? InfoPanel.Style.METAL : InfoPanel.Style.WOOD;
    }

    private int buttonV() {
        return menu.isForge() ? BUTTON_METAL_V : BUTTON_V;
    }

    static final int NAME_FIELD_X = 70;
    private static final int NAME_FIELD_Y = 7;
    private static final int NAME_FIELD_W = 92;
    private static final int NAME_FIELD_H = 12;
    private static final int NAME_MAX_LENGTH = 40;

    private static final float GHOST_ALPHA = 0.4F;
    private static final float COVER_ALPHA = 0.82F;
    private static final float SLOT_BACKGROUND_ALPHA = 0.28F;
    private static final float PREVIEW_SCALE = 3.7F;

    @Nullable
    private EditBox nameField;

    @Nullable
    private Component toolCaption;
    private List<Component> toolLines = List.of();
    @Nullable
    private Component traitCaption;
    private List<Component> traitLines = List.of();
    private int toolScroll;
    private int traitScroll;
    private int draggingPanel = -1;
    /** The selection grid's page (#733). {@link #init} opens the selected tool's, or the {@link #lastPage}. */
    private int page;
    /** The page last looked at, for the next station that opens without a tool selected. */
    private static int lastPage;
    /**
     * The roster index {@link #page} was last set for (#733): a station's selected tab can change
     * from outside a sidebar click on the visible page -- JEI's recipe transfer, another player at
     * the same station, or (in the screenshot harness) a scripted selection right after open -- and
     * none of those routes touches {@link #page} on their own. {@link #containerTick} compares this
     * against the menu's live selection each tick and only jumps the page on the edge, so paging
     * around to browse a page with nothing selected on it still works.
     */
    private int lastSelectedTab = -1;
    @Nullable
    private Button previousPage;
    @Nullable
    private Button nextPage;
    private final SideInventoryPanel sidePanel =
            new SideInventoryPanel(ToolStationMenu.SIDE_PANEL_X, ToolStationMenu.SIDE_PANEL_Y);
    /** Issue #1043's armor stand preview, open only while there is armor to show ({@link #updatePreview}). */
    private final StandPreview preview = new StandPreview();
    /**
     * The planner's pinned blueprint (issue #1240), re-read on every {@link #init} -- which is also
     * what runs when the planner closes back onto this screen -- or empty with none pinned.
     */
    private Optional<Blueprint> bookmarked = Optional.empty();
    /** The plan on show: the paper blueprint in the player's hand (issue #1559), or else {@link #bookmarked}. */
    @Nullable
    private Blueprint pinned;
    @Nullable
    private PlannerWidgets.TextButton assembleButton;
    /**
     * Issue #1240's planner and assemble buttons. Issue #1339 moved them from under the info panels
     * to just above the selection grid's top beam, left-aligned with the grid, where new players look first.
     */
    private static final int PLANNER_BUTTON_W = 62;
    private static final int PLANNER_BUTTON_H = 16;
    private static final int PLANNER_BUTTON_GAP = 2;

    public ToolStationScreen(ToolStationMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        imageWidth = BASE_WIDTH;
        imageHeight = BASE_HEIGHT;
        inventoryLabelY = imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        nameField = new EditBox(font, leftPos + NAME_FIELD_X, topPos + NAME_FIELD_Y, NAME_FIELD_W, NAME_FIELD_H,
                Component.translatable("gui.forgeweave.tool_station.name"));
        nameField.setBordered(false);
        nameField.setMaxLength(NAME_MAX_LENGTH);
        nameField.setTextColor(0xFFFFFF);
        // The menu outlives a resize (which re-runs init), so it is also where the typed name is kept.
        nameField.setValue(menu.getToolName());
        nameField.setResponder(this::onNameChanged);
        addRenderableWidget(nameField);
        List<Integer> tabs = menu.visibleTabs();
        grid = ToolStationSelection.fit(tabs.size(), leftPos, height - topPos, !menu.sideSlots.isEmpty(),
                slot -> ToolStationTabs.onOnePage(ToolStationTabs.get(tabs.get(slot - 1)), ToolStationTabs.get(tabs.get(slot))));
        preview.close(); // updateInfo below opens it again where this window has it
        // #733: open on the page that holds the station's current selection. Repair is what a station
        // opens with, so it says nothing about the page the player wants.
        lastSelectedTab = tabs.indexOf(menu.getSelectedTab());
        page = menu.getSelectedTab() == ToolStationTabs.REPAIR ? grid.clampPage(lastPage) : grid.pageOf(lastSelectedTab);
        lastPage = page;
        previousPage = addRenderableWidget(Button.builder(
                        Component.translatable("gui.forgeweave.tool_station.previous_page"), button -> turnPage(-1))
                .bounds(leftPos + grid.x(0), topPos + grid.arrowsY(), BUTTON_SIZE, BUTTON_SIZE).build());
        nextPage = addRenderableWidget(Button.builder(
                        Component.translatable("gui.forgeweave.tool_station.next_page"), button -> turnPage(1))
                .bounds(leftPos + grid.nextArrowX(), topPos + grid.arrowsY(), BUTTON_SIZE, BUTTON_SIZE).build());
        updatePageArrows();
        int buttonsX = plannerButtonsX();
        int buttonsY = plannerButtonsY();
        addRenderableWidget(new PlannerWidgets.TextButton(panelStyle(), Component.translatable("gui.forgeweave.planner.open"),
                        () -> minecraft.setScreen(new PlannerScreen(this, planOfLoadedTool().or(this::planInHand)))))
                .place(new ScreenRectangle(buttonsX, buttonsY, PLANNER_BUTTON_W, PLANNER_BUTTON_H));
        bookmarked = PlannerBookmarks.pinned().flatMap(code -> {
            try {
                return Optional.of(Blueprint.decode(code, Blueprint.ids(registries())));
            } catch (Blueprint.InvalidCode e) {
                return Optional.empty(); // a pin whose material left the pack: the planner says why
            }
        });
        assembleButton = addRenderableWidget(new PlannerWidgets.TextButton(panelStyle(),
                Component.translatable("gui.forgeweave.planner.assemble"), this::assemblePinned));
        assembleButton.place(new ScreenRectangle(
                buttonsX + PLANNER_BUTTON_W + PLANNER_BUTTON_GAP, buttonsY, PLANNER_BUTTON_W, PLANNER_BUTTON_H));
        updateInfo();
    }

    /** The plan of the finished tool in the station, which is how a player copies one (issue #1562). */
    private Optional<Blueprint> planOfLoadedTool() {
        return Blueprint.of(menu.getSlot(ToolStationMenu.HEAD_SLOT).getItem());
    }

    /** The plan on the paper blueprint the player is holding. A sheet works from the hand and stays there. */
    private Optional<Blueprint> planInHand() {
        return minecraft == null || minecraft.player == null ? Optional.empty() : BlueprintItem.held(minecraft.player);
    }

    private int plannerButtonsX() {
        return leftPos + grid.x(0);
    }

    /**
     * Above the grid's beam, which sits at {@code topPos}. Vanilla caps the GUI scale so the scaled
     * window is at least 240 high, which leaves {@code topPos} at 33 or more: the row always fits.
     */
    private int plannerButtonsY() {
        return topPos - PLANNER_BUTTON_GAP - PLANNER_BUTTON_H;
    }

    /**
     * The one-click fill (issue #1240): the server redoes every check, see {@code FillBlueprintPayload}. Only
     * the parts are sent. Modifiers go on a finished tool, by hand and by the station's usual rules.
     */
    private void assemblePinned() {
        if (pinned != null && pinnedFill().filter(BlueprintFill::complete).isPresent()) {
            PacketDistributor.sendToServer(new FillBlueprintPayload(menu.containerId,
                    pinned.withModifiers(List.of()).encode()));
        }
    }

    private Optional<BlueprintFill> pinnedFill() {
        return pinned == null || minecraft == null || minecraft.player == null
                ? Optional.empty()
                : menu.blueprintFill(pinned, minecraft.player.getInventory().items);
    }

    /**
     * Shows the armor stand while there is armor to put on it: an armor tab is selected, or the piece
     * in the station is armor, which is how the repair tab shows what a modifier does to its look.
     * Every other tool leaves it out, so the buttons get its room. {@link ToolStationSelection} keeps
     * its place free, and nothing moves when it appears. A page that is full in a small window has none.
     *
     * <p>A neighbour's side inventory starts right under the buttons and runs through that place
     * (issue #1043), so a station with a chest beside it keeps the chest and never shows the stand.
     *
     * @param subject the tool the info panels describe, or empty
     * @param shown what the stand wears, or empty for a bare one
     */
    private void updatePreview(Tab tab, ItemStack subject, ItemStack shown) {
        boolean armor = subject.isEmpty()
                ? !tab.isRepair() && tab.tool() instanceof ArmorItem
                : subject.getItem() instanceof ArmorItem;
        ToolStationSelection.Stand place = armor && menu.sideSlots.isEmpty()
                ? grid.stand(page, leftPos, height - topPos)
                : null;
        if (place == null) {
            preview.close();
            return;
        }
        if (!preview.isOpen()) {
            preview.open(minecraft == null ? null : minecraft.level,
                    leftPos + place.x(), topPos + place.y(), place.scale(), place.width());
        }
        preview.setItem(shown);
    }

    @Override
    public void removed() {
        super.removed();
        preview.close(); // no entity outlives the screen
    }

    private void turnPage(int delta) {
        showPage(grid.clampPage(page + delta));
        updateInfo();
    }

    private void showPage(int shown) {
        page = shown;
        lastPage = shown;
        preview.close(); // each page has its own place for it, and updateInfo opens it there
        updatePageArrows();
    }

    /** Upstream's {@code setButtonPositions}: no arrows at all on one page, else each only where it can go. */
    private void updatePageArrows() {
        if (previousPage != null) {
            previousPage.visible = page > 0;
        }
        if (nextPage != null) {
            nextPage.visible = page < grid.pageCount() - 1;
        }
    }

    /** The roster positions the grid currently shows, {@code [from, to)} in {@link ToolStationMenu#visibleTabs}. */
    private int pageFrom() {
        return grid.firstIndex(page);
    }

    private int pageTo() {
        return grid.endIndex(page);
    }

    private void onNameChanged(String name) {
        if (name.equals(menu.getToolName())) {
            return;
        }
        // Applied to this client's own menu before the payload goes up (issue #597), which is what
        // vanilla AnvilScreen#onNameChanged does with menu.setItemName: it leaves one string to keep
        // honest, so no tick between two keystrokes can find a stale name and force it into the box.
        menu.setToolName(name);
        // Server-authoritative all the same: the server menu applies (and validates) the name onto
        // the output stack, and the renamed stack comes back down the ordinary slot sync. Upstream
        // sends per keystroke too.
        PacketDistributor.sendToServer(new RenameStationItemPayload(menu.containerId, name));
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        // Parity audit T11 (issue #443): another player at this station typed, and the server echoed
        // their text onto this menu over RenameStationItemPayload. Polled rather than pushed straight
        // at the widget so the payload handler stays side-agnostic. The decision to take it lives in
        // ToolStationMenu#renameFieldUpdate, where a unit test can reach it (issue #597).
        ToolStationMenu.renameFieldUpdate(menu.getToolName(), nameField.getValue())
                .ifPresent(nameField::setValue);
        // #733: follow the selection to whichever page now holds it, but only on the edge -- so
        // paging around this screen's own arrows to look at a page with nothing selected on it
        // still works, instead of snapping back every tick.
        int selectedTab = menu.visibleTabs().indexOf(menu.getSelectedTab());
        if (selectedTab != lastSelectedTab) {
            lastSelectedTab = selectedTab;
            showPage(grid.pageOf(selectedTab));
        }
        updateInfo();
    }

    // ------------------------------------------------------------------ info panel contents

    /** Upstream {@code GuiToolStation#updateDisplay}'s three-way split, kept in the same order. */
    private void updateInfo() {
        Tab tab = menu.tab();
        ItemStack output = menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem();
        ItemStack head = menu.getSlot(ToolStationMenu.HEAD_SLOT).getItem();
        ItemStack subject = !output.isEmpty() ? output : ToolAssemblyRecipes.isAssembled(head) ? head : ItemStack.EMPTY;
        // Issue #1043, upstream's own order in ToolTableScreen#updateDisplay: the stand shows the
        // result, and falls back to the tool already loaded when there is no result to show yet.
        // #1081 adds one more fallback for the armor tabs, whose four pieces are told apart by the
        // plating: with a chest plating in and the maille still missing there is no result yet, so
        // the stand wears a bare chestplate to show which piece the loaded plating is heading for.
        // Untinted grey, as any materialless piece renders (ArmorPieceItem#layerMaterial).
        updatePreview(tab, subject, !subject.isEmpty() || !isFamily(tab) || head.isEmpty()
                ? subject
                : new ItemStack(tab.resolve(head).tool().get()));

        if (!subject.isEmpty()) {
            describeTool(subject);
            if (subject == output) {
                // First in the panel, so it is read without scrolling before the result is taken: a
                // damaged tool uses up its old head, an old armor piece loses its kept bonus to the
                // first swap (#1481), a stronger modifier takes the place of a weaker one (#1498).
                List<Component> lines = new ArrayList<>(StationText.usedUpPartWarnings(head, output));
                StationText.swapWarning(registries(), head, output).ifPresent(lines::add);
                lines.addAll(StationText.replacedModifiers(head, output));
                if (!lines.isEmpty()) {
                    lines.add(null);
                    lines.addAll(toolLines);
                    toolLines = lines;
                }
            }
        } else {
            toolCaption = tab.title();
            toolLines = List.of(Component.translatable(tab.descriptionKey()));
            if (tab.isRepair()) {
                traitCaption = null;
                traitLines = List.of();
            } else {
                traitCaption = Component.translatable("gui.forgeweave.tool_station.components");
                traitLines = componentLines(tab);
            }
        }
        // Why the loaded slots can't produce anything (issues #105, #378). Upstream shows its
        // TinkerGuiException text in this same panel; the menu resolves the answer from the synced
        // modifier-recipe registry, so no packet is involved.
        //
        // #378 makes it upstream's takeover rather than a red line appended to whatever was already
        // there (GuiToolStation:562-575): the caption becomes ERROR/WARNING, the body becomes the
        // message alone, and the trait panel is blanked outright. Appending was the bug -- the
        // message landed under a full panel of stats, so on anything but the shortest tool it was
        // below the fold and the player saw an unexplained empty output slot.
        // Issue #1240: with nothing loaded to describe, a pinned blueprint takes the second panel and
        // lists its parts -- green in the station, white in the inventory, red where still missing.
        pinned = planInHand().or(() -> bookmarked).orElse(null);
        if (assembleButton != null) {
            assembleButton.visible = pinned != null;
            // Live only while every part is carried and at least one still has to move.
            assembleButton.active = pinnedFill().filter(BlueprintFill::complete)
                    .filter(fill -> !fill.moves().isEmpty()).isPresent();
        }
        if (pinned != null && subject.isEmpty()) {
            describePinned(pinned);
        } else if (pinned != null && !pinned.modifiers().isEmpty()
                && Blueprint.of(subject).filter(pinned::sameParts).isPresent()) {
            describeModifiersLeft(pinned, subject);
        }
        StationMenu.Rejection rejection = menu.rejection();
        if (rejection != null) {
            toolCaption = rejection.caption();
            toolLines = rejection.body();
            traitCaption = null;
            traitLines = List.of();
        }
        toolScroll = Math.min(toolScroll, InfoPanel.maxScroll(font, InfoPanel.WIDTH, InfoPanel.HEIGHT, true, toolLines));
        traitScroll = Math.min(traitScroll,
                InfoPanel.maxScroll(font, InfoPanel.WIDTH, InfoPanel.HEIGHT, traitCaption != null, traitLines));
    }

    private void describeTool(ItemStack tool) {
        toolCaption = tool.getHoverName();

        List<Component> lines = new ArrayList<>(StationText.toolStats(tool));
        ToolMaterials materials = tool.get(ForgeweaveDataComponents.TOOL_MATERIALS.get());
        List<Component> armorParts = StationText.armorParts(registries(), tool);
        if (!armorParts.isEmpty()) {
            lines.add(null);
            lines.add(Component.translatable("gui.forgeweave.tool_station.parts").withStyle(ChatFormatting.UNDERLINE));
            lines.addAll(armorParts);
        } else if (materials != null) {
            lines.add(null);
            lines.add(Component.translatable("gui.forgeweave.tool_station.materials").withStyle(ChatFormatting.UNDERLINE));
            lines.addAll(StationText.toolMaterials(registries(), materials));
        }
        lines.add(null);
        lines.add(Component.translatable("gui.forgeweave.tool_station.modifiers").withStyle(ChatFormatting.UNDERLINE));
        lines.addAll(StationText.toolModifiers(tool));
        if (ToolItem.isBroken(tool)) {
            lines.add(null);
            lines.add(Component.translatable("tooltip.forgeweave.broken").withStyle(ChatFormatting.DARK_RED));
        }
        toolLines = lines;

        traitCaption = Component.translatable("gui.forgeweave.tool_station.traits");
        // Each trait in its granting material's colour, as upstream's info panel does (issue #64).
        List<Component> traits = new ArrayList<>();
        if (materials != null) {
            traits.addAll(StationText.toolTraits(registries(), StationText.traitIdsOf(tool), tool));
            traits.addAll(StationText.armorTraitNotes(registries(), tool));
        }
        traitLines = traits.isEmpty()
                ? List.of(Component.translatable("gui.forgeweave.tool_station.no_traits").withStyle(ChatFormatting.GRAY))
                : traits;
    }

    private void describePinned(Blueprint blueprint) {
        Optional<BlueprintFill> fill = pinnedFill();
        ToolAssemblyRecipes.Entry entry = blueprint.entry().orElseThrow();
        traitCaption = Component.translatable("gui.forgeweave.planner.pinned_caption",
                new ItemStack(entry.tool().get()).getHoverName());
        if (fill.isEmpty()) {
            traitLines = List.of(Component.translatable("gui.forgeweave.tool_station.needs_forge")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        List<Component> lines = new ArrayList<>(entry.slotCount());
        for (int i = 0; i < entry.slotCount(); i++) {
            int slot = i;
            ResourceLocation material = blueprint.materials().get(slot);
            if (MaterialDisplay.lookup(registries(), material).isEmpty()) {
                lines.add(Component.literal(" * ").append(Component.translatable(
                        "tooltip.forgeweave.blueprint.missing_material", material.toString())).withStyle(ChatFormatting.RED));
                continue;
            }
            boolean missing = fill.get().missing().contains(slot);
            boolean carried = fill.get().moves().stream().anyMatch(move -> move.to() == slot);
            Component name = Component.literal(" * ")
                    .append(Blueprint.part(entry, slot, blueprint.materials().get(slot)).getHoverName());
            lines.add(name.copy().withStyle(missing ? ChatFormatting.RED : carried ? ChatFormatting.WHITE : ChatFormatting.GREEN));
        }
        blueprint.check(registries()).map(ModifierPlanText::later).ifPresent(lines::addAll);
        traitLines = lines;
    }

    /** The plan's second half: its tool is built, so say which modifiers it still needs. The traits move below. */
    private void describeModifiersLeft(Blueprint blueprint, ItemStack tool) {
        List<ItemStack> carried = new ArrayList<>(minecraft.player.getInventory().items);
        carried.addAll(minecraft.player.getInventory().offhand);
        blueprint.check(registries()).ifPresent(whole -> {
            List<Component> lines = new ArrayList<>(ModifierPlanText.remaining(registries(), whole, tool, carried));
            lines.add(null);
            lines.add(traitCaption.copy().withStyle(ChatFormatting.UNDERLINE));
            lines.addAll(traitLines);
            traitLines = lines;
            traitCaption = Component.translatable("gui.forgeweave.planner.pinned_caption",
                    new ItemStack(tool.getItem()).getHoverName());
        });
    }

    /** " * Part Name" per required component, red while its slot doesn't hold that part yet. */
    private List<Component> componentLines(Tab tab) {
        List<Component> lines = new ArrayList<>(tab.slots().size());
        // #1081: on an armor tab the parts listed are the ones the plating already in the slot asks
        // for, so "Chest Plating" replaces the generic line the moment one goes in. Until then the
        // plating line names no piece, because any of the four would do -- upstream's own
        // pattern.tconstruct.plating, which its layout gives that shared slot.
        ItemStack first = menu.getSlot(ToolStationMenu.HEAD_SLOT).getItem();
        ToolAssemblyRecipes.Entry entry = tab.resolve(first);
        for (int i = 0; i < tab.slots().size(); i++) {
            Item part = entry.part(i);
            boolean satisfied = menu.getSlot(i).getItem().is(part);
            Component partName = isFamily(tab) && i == ToolStationMenu.HEAD_SLOT && first.isEmpty()
                    ? Component.translatable("gui.forgeweave.tool_station.plating")
                    : new ItemStack(part).getHoverName();
            Component name = Component.literal(" * ").append(partName);
            lines.add(satisfied ? name : name.copy().withStyle(ChatFormatting.RED));
        }
        return lines;
    }


    @Nullable
    private HolderLookup.Provider registries() {
        return minecraft == null || minecraft.level == null ? null : minecraft.level.registryAccess();
    }

    // ------------------------------------------------------------------ rendering

    @Override
    protected void renderPanel(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, BASE_WIDTH, BASE_HEIGHT, SHEET, SHEET);
        renderToolPreview(graphics);
        renderSlots(graphics);
        renderSidebar(graphics, mouseX, mouseY);
        renderInfoPanels(graphics);
        sidePanel.render(graphics, menu, leftPos, topPos, imageHeight, menu.sideSlots, menu.sideInventorySlotCount);
        if (nameField != null && nameField.isFocused()) {
            graphics.blit(TEXTURE, leftPos + NAME_FIELD_X - 2, topPos + NAME_FIELD_Y - 1,
                    TEXT_FIELD_U, TEXT_FIELD_V, TEXT_FIELD_W, TEXT_FIELD_H, SHEET, SHEET);
        }
        // Last, as upstream's renderBg draws its own armor stand last: it is 3D, so it has to land on
        // top of the flat chrome around it rather than under the next blit.
        preview.render(graphics);
    }

    /**
     * Upstream's oversized preview of what the selected tab builds, dimmed by the panel's own
     * translucent cover so the slots on top of it stay legible. Both branches are drawn at
     * upstream's own {@code 3.7x} from its own {@code (10, 22)} origin -- including the repair tab's
     * anvil, which upstream blows up to the same size as a tool rather than leaving slot-sized.
     *
     * <p>Issue #733: a build tab's preview is the piece <em>as the slots would assemble it</em> --
     * each layer in the colour of the part sitting in its slot, layers whose part is still missing
     * in {@link ToolStationPreview#MISSING} grey -- where 1.12 painted every preview in the fixed
     * GUI tints the sidebar icons still use.
     */
    private void renderToolPreview(GuiGraphics graphics) {
        Tab tab = menu.tab();
        ItemStack plating = menu.getSlot(ToolStationMenu.HEAD_SLOT).getItem();
        graphics.pose().pushPose();
        graphics.pose().translate(leftPos + 10.0F, topPos + 22.0F, 0.0F);
        graphics.pose().scale(PREVIEW_SCALE, PREVIEW_SCALE, 1.0F);
        if (tab.isRepair()) {
            graphics.blit(ICONS, 0, 0, ANVIL_U, ANVIL_V, SLOT_SPRITE_SIZE, SLOT_SPRITE_SIZE, SHEET, SHEET);
        } else if (isFamily(tab) && plating.isEmpty()) {
            // #1081: four pieces share this tab and nothing has picked one yet, so the preview shows
            // the same glyph the button does instead of guessing at a piece.
            renderFamilyIcon(graphics, tab, 0, 0);
        } else {
            ToolAssemblyRecipes.Entry entry = tab.resolve(plating);
            renderToolLayers(graphics, entry, 0, 0, ToolStationPreview.layerColors(entry,
                    slot -> menu.getSlot(slot).getItem(), ForgeweaveItemColors::materialColor));
        }
        graphics.pose().popPose();

        graphics.setColor(1.0F, 1.0F, 1.0F, COVER_ALPHA);
        graphics.blit(TEXTURE, leftPos + 7, topPos + 18, COVER_U, COVER_V, COVER_W, COVER_H, SHEET, SHEET);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /**
     * A tool drawn the way upstream draws it as a picture: its three model layers blitted in order
     * and tinted with the fixed GUI material colours, never with whatever is in the slots. Blitting
     * the layer files directly rather than rendering the item stack is what makes that tinting
     * possible at all -- the item's own colour handler reads the {@code TOOL_MATERIALS} component,
     * which a preview stack has never had (GUI blits bypass the block atlas, so no atlas entry is
     * needed for these).
     */
    static void renderToolLayers(GuiGraphics graphics, ToolAssemblyRecipes.Entry entry, int x, int y) {
        List<ToolConstants.PartSlot> parts = entry.constants().parts();
        List<Integer> colors = new ArrayList<>();
        for (int slot : ToolArt.layerSlots(parts)) {
            colors.add(TOOL_LAYER_COLORS.get(parts.get(slot).role()));
        }
        renderToolLayers(graphics, entry, x, y, colors);
    }

    /** As above with one 0xRRGGBB per layer, in {@link ToolArt#layers} order. */
    static void renderToolLayers(GuiGraphics graphics, ToolAssemblyRecipes.Entry entry, int x, int y,
            List<Integer> colors) {
        // #1066: the entry's own id, not the item's path -- a tool registered from another mod
        // carries its namespace here, which is what routes its layers to its own art.
        String path = entry.constants().id();
        // One layer per part, which is how every tool's model is built (ToolArt): a two-part weapon
        // (battlesign, frying pan, dagger -- issue #155) simply has no binding layer to draw.
        List<String> layers = ToolArt.layers(entry.constants().parts());
        for (int layer = 0; layer < layers.size(); layer++) {
            int color = colors.get(layer);
            graphics.setColor((color >> 16 & 0xFF) / 255.0F, (color >> 8 & 0xFF) / 255.0F, (color & 0xFF) / 255.0F, 1.0F);
            ResourceLocation texture = ToolArt.layerTexture(path, layers.get(layer));
            graphics.blit(
                    texture.withPath(file -> "textures/" + file + ".png"),
                    x, y, 0, 0, 16, 16, 16, 16);
        }
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Slot plate, border and -- while empty -- the ghost of whatever belongs in that slot. */
    private void renderSlots(GuiGraphics graphics) {
        Tab tab = menu.tab();
        // #1081: on an armor tab every ghost past the first follows the plating that is already in,
        // because that is what says which piece is being built.
        ToolAssemblyRecipes.Entry entry =
                tab.isRepair() ? null : tab.resolve(menu.getSlot(ToolStationMenu.HEAD_SLOT).getItem());
        // The selected tab's own slot count, not the container's: a build tab hides the repair
        // tab's two extra reagent slots (ToolStationMenu's inputSlot#isActive draws the same line).
        for (int i = 0; i < tab.slots().size(); i++) {
            var slot = menu.getSlot(i);
            int x = leftPos + slot.x - 1;
            int y = topPos + slot.y - 1;

            graphics.setColor(1.0F, 1.0F, 1.0F, SLOT_BACKGROUND_ALPHA);
            graphics.blit(TEXTURE, x, y, SLOT_BACKGROUND_U, SLOT_SPRITE_V,
                    SLOT_SPRITE_SIZE, SLOT_SPRITE_SIZE, SHEET, SHEET);
            graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            graphics.blit(TEXTURE, x, y, SLOT_BORDER_U, SLOT_SPRITE_V,
                    SLOT_SPRITE_SIZE, SLOT_SPRITE_SIZE, SHEET, SHEET);

            if (slot.hasItem()) {
                continue;
            }
            if (tab.isRepair()) {
                graphics.blit(ICONS, x, y, REPAIR_ICON_U[i], REPAIR_ICON_V,
                        SLOT_SPRITE_SIZE, SLOT_SPRITE_SIZE, SHEET, SHEET);
            } else {
                graphics.setColor(1.0F, 1.0F, 1.0F, GHOST_ALPHA);
                // The plating slot of an armor tab takes any of the four, so its ghost is upstream's
                // own generic plating outline rather than one piece's (#1081); every other slot ghosts
                // the part the resolved piece wants there.
                ResourceLocation ghost = isFamily(tab) && i == ToolStationMenu.HEAD_SLOT
                        ? PLATING_ICON
                        : partTexture(entry.part(i));
                graphics.blit(ghost, leftPos + slot.x, topPos + slot.y, 0, 0, 16, 16, 16, 16);
                graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            }
        }
    }

    /** Whether this tab stands for a family of pieces rather than one item (issue #1081). */
    private static boolean isFamily(Tab tab) {
        return tab.entries().size() > 1;
    }

    /**
     * The glyph a family tab shows for the whole set: upstream's plate armor icon for the light one,
     * the heavy chestplate's own layers for the heavy one. Drawn into the usual 16x16 box.
     */
    private void renderFamilyIcon(GuiGraphics graphics, Tab tab, int x, int y) {
        if (ToolAssemblyRecipes.isLargeTool(tab.entry())) {
            renderToolLayers(graphics, tab.entries().stream()
                    .filter(entry -> entry.constants().id().equals(ToolConstants.HEAVY_CHESTPLATE.id()))
                    .findFirst().orElse(tab.entry()), x, y);
            return;
        }
        graphics.blit(ARMOR_ICON, x, y, 0, 0, 16, 16, 16, 16);
    }

    /** A part item's own inventory sprite, blitted straight from its file (GUI draws bypass the atlas). */
    static ResourceLocation partTexture(Item part) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(part);
        return derivedOrOriginal(
                ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "textures/derived/item/" + id.getPath() + ".png"),
                ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "textures/item/" + id.getPath() + ".png"));
    }

    /**
     * Part and tool art is ported from the clone and lives under {@code textures/derived/}
     * (CLAUDE.md); a part with no upstream art to derive from would be freshly authored and live
     * under the plain {@code textures/item/} folder instead, which is also the only folder the block
     * atlas stitches without an {@code atlases/blocks.json} source of its own. As of issue #198 every
     * shipped part's base texture is derived (the last three exceptions -- vein_hammer_head,
     * curved_blade, katana_blade -- were replaced by scripts/derive_m3_weapon_art.py), but this picks
     * whichever of the two actually ships, so a future part with no upstream counterpart still needs
     * no hardcoded list here or a copy in the wrong tree.
     */
    private static ResourceLocation derivedOrOriginal(ResourceLocation derived, ResourceLocation original) {
        return Minecraft.getInstance().getResourceManager().getResource(derived).isPresent() ? derived : original;
    }

    private void renderSidebar(GuiGraphics graphics, int mouseX, int mouseY) {
        int selected = menu.getSelectedTab();
        // #336: one button per tab this block offers, packed from the top -- a Tool Station leaves no
        // holes where the Tool Forge tier's tabs would be, it simply has a shorter column.
        List<Integer> tabs = menu.visibleTabs();
        for (int slot = pageFrom(); slot < pageTo(); slot++) {
            int index = tabs.get(slot);
            int x = leftPos + grid.x(slot);
            int y = topPos + grid.y(slot);
            boolean hovered = isHovering(grid.x(slot), grid.y(slot), BUTTON_SIZE, BUTTON_SIZE, mouseX, mouseY);
            int u = index == selected ? BUTTON_PRESSED_U : hovered ? BUTTON_HOVER_U : BUTTON_IDLE_U;
            graphics.blit(ICONS, x, y, u, buttonV(), BUTTON_SIZE, BUTTON_SIZE, SHEET, SHEET);

            Tab tab = ToolStationTabs.get(index);
            if (tab.isRepair()) {
                graphics.blit(ICONS, x, y, ANVIL_U, ANVIL_V, BUTTON_SIZE, BUTTON_SIZE, SHEET, SHEET);
            } else if (isFamily(tab)) {
                renderFamilyIcon(graphics, tab, x + 1, y + 1);
            } else {
                renderToolLayers(graphics, tab.entry(), x + 1, y + 1);
            }
        }
        beam(graphics, panelStyle(), leftPos + grid.x(0) - BEAM_END_W, topPos, grid.width());
        if (grid.paged() && !preview.isOpen()) { // the stand can take the place between the arrows
            String pages = page + 1 + "/" + grid.pageCount();
            if (font.width(pages) <= grid.width() - 2 * BUTTON_SIZE) {
                graphics.drawCenteredString(font, pages, leftPos + grid.x(0) + grid.width() / 2,
                        topPos + grid.arrowsY() + (BUTTON_SIZE - font.lineHeight) / 2 + 1, 0xFFFFFF);
            }
        }
    }

    private void renderInfoPanels(GuiGraphics graphics) {
        beam(graphics, panelStyle(), panelX() - BEAM_END_W, topPos, InfoPanel.WIDTH);
        InfoPanel.render(graphics, font, panelX(), panelY(), InfoPanel.WIDTH, InfoPanel.HEIGHT,
                panelStyle(), toolCaption, toolLines, toolScroll);
        InfoPanel.render(graphics, font, panelX(), traitPanelY(),
                InfoPanel.WIDTH, InfoPanel.HEIGHT, panelStyle(), traitCaption, traitLines, traitScroll);
    }

    /** Upstream's horizontal beam that visually ties a side module to the main panel. */
    static void beam(GuiGraphics graphics, InfoPanel.Style style, int x, int y, int width) {
        int v = style == InfoPanel.Style.METAL ? BEAM_METAL_V : BEAM_V;
        graphics.blit(TEXTURE, x, y, 0, v, BEAM_END_W, BEAM_H, SHEET, SHEET);
        graphics.blit(TEXTURE, x + BEAM_END_W, y, width, BEAM_H, BEAM_CENTER_U, v, BEAM_CENTER_W, BEAM_H, SHEET, SHEET);
        graphics.blit(TEXTURE, x + BEAM_END_W + width, y, BEAM_RIGHT_U, v, BEAM_END_W, BEAM_H, SHEET, SHEET);
    }

    // ------------------------------------------------------------------ sidebar input

    /**
     * Issue #68 fix 4: the tab sidebar, both info panels and the side panel all hang outside {@code
     * imageWidth}. Issue #79: each of the first two is also topped by a {@link #beam}, which starts
     * {@link #BEAM_END_W} left of the module and ends the same distance past its right edge -- so
     * both rectangles are 2px wider on each side than the module they cover, or JEI draws its item
     * list over the beam end-caps.
     */
    @Override
    public List<Rect2i> extraGuiAreas() {
        List<Rect2i> areas = super.extraGuiAreas(); // the station-group tab row (issue #78)
        areas.add(new Rect2i(leftPos + grid.x(0) - BEAM_END_W, topPos, grid.width() + BEAM_END_W * 2,
                grid.bottom(page)));
        areas.add(new Rect2i(leftPos + BASE_WIDTH + PANEL_GAP - BEAM_END_W, topPos,
                InfoPanel.WIDTH + BEAM_END_W * 2, PANEL_TOP + InfoPanel.HEIGHT * 2 + PANEL_SPACING));
        if (!menu.sideSlots.isEmpty()) {
            areas.add(sidePanel.bounds());
        }
        // Issue #1043: the stand hangs off the panel's bottom-left like the sidebar hangs off its
        // left, so JEI is told about it the same way. Only while it is actually open.
        if (preview.isOpen()) {
            areas.add(preview.bounds());
        }
        areas.add(new Rect2i(plannerButtonsX(), plannerButtonsY(), PLANNER_BUTTON_W * 2 + PLANNER_BUTTON_GAP,
                PLANNER_BUTTON_H));
        return areas;
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
        List<Integer> tabs = menu.visibleTabs();
        for (int slot = pageFrom(); slot < pageTo(); slot++) {
            if (isHovering(grid.x(slot), grid.y(slot), BUTTON_SIZE, BUTTON_SIZE, mouseX, mouseY)) {
                graphics.renderTooltip(font, ToolStationTabs.get(tabs.get(slot)).title(), mouseX, mouseY);
                return;
            }
        }
        // #1043: upstream leaves the ring under the stand unlabelled, which reads as decoration
        // rather than as something to drag. One line of hover text is the whole of the deviation.
        if (preview.isMouseOver(mouseX, mouseY)) {
            graphics.renderTooltip(font,
                    Component.translatable("gui.forgeweave.tool_station.rotate_preview"), mouseX, mouseY);
            return;
        }
        // Hovering a modifier row in the tool info panel explains the effect (issue #258): the rows
        // StationText#toolModifiers builds carry SHOW_TEXT hover events, so this only asks the panel
        // which style sits under the mouse and lets vanilla render whatever hover event it carries
        // (lines without one -- materials, the slots-left line -- no-op inside the call). Issue #376
        // gives the stat rows and the trait panel's rows the same treatment, so the second panel has
        // to be asked too.
        Style hovered = InfoPanel.hoveredStyle(font, panelX(), panelY(),
                InfoPanel.WIDTH, InfoPanel.HEIGHT, toolCaption != null, toolLines, toolScroll, mouseX, mouseY);
        if (hovered == null) {
            hovered = InfoPanel.hoveredStyle(font, panelX(), traitPanelY(), InfoPanel.WIDTH, InfoPanel.HEIGHT,
                    traitCaption != null, traitLines, traitScroll, mouseX, mouseY);
        }
        if (hovered != null) {
            graphics.renderComponentHoverEffect(font, hovered, mouseX, mouseY);
        }
    }

    private int panelX() {
        return leftPos + BASE_WIDTH + PANEL_GAP;
    }

    private int panelY() {
        return topPos + PANEL_TOP;
    }

    private int traitPanelY() {
        return topPos + PANEL_TOP + InfoPanel.HEIGHT + PANEL_SPACING;
    }

    /**
     * Issue #376: both info panels and the side inventory now carry a draggable slider. {@code -1}
     * is "nothing grabbed"; the two panels are told apart by index because they share every
     * dimension but their y.
     */
    private static final int NO_PANEL = -1;
    private static final int TOOL_PANEL = 0;
    private static final int TRAIT_PANEL = 1;

    @Override
    protected boolean sliderClicked(double mouseX, double mouseY) {
        if (sidePanel.sliderClicked(mouseX, mouseY)) {
            return true;
        }
        if (InfoPanel.overSlider(font, panelX(), panelY(), InfoPanel.WIDTH, InfoPanel.HEIGHT,
                toolCaption != null, toolLines, mouseX, mouseY)) {
            draggingPanel = TOOL_PANEL;
        } else if (InfoPanel.overSlider(font, panelX(), traitPanelY(), InfoPanel.WIDTH, InfoPanel.HEIGHT,
                traitCaption != null, traitLines, mouseX, mouseY)) {
            draggingPanel = TRAIT_PANEL;
        } else {
            return false;
        }
        return sliderDragged(mouseX, mouseY);
    }

    @Override
    protected boolean sliderDragged(double mouseX, double mouseY) {
        if (sidePanel.sliderDragged(mouseY)) {
            return true;
        }
        if (draggingPanel == TOOL_PANEL) {
            toolScroll = InfoPanel.sliderScroll(font, panelY(), InfoPanel.WIDTH, InfoPanel.HEIGHT,
                    toolCaption != null, toolLines, mouseY);
        } else if (draggingPanel == TRAIT_PANEL) {
            traitScroll = InfoPanel.sliderScroll(font, traitPanelY(), InfoPanel.WIDTH, InfoPanel.HEIGHT,
                    traitCaption != null, traitLines, mouseY);
        } else {
            return false;
        }
        return true;
    }

    @Override
    protected void sliderReleased() {
        sidePanel.sliderReleased();
        draggingPanel = NO_PANEL;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (preview.mouseClicked(mouseX, mouseY)) {
            return true; // grabbed the stand; see StandPreview#mouseClicked for why it is swallowed
        }
        List<Integer> tabs = menu.visibleTabs();
        for (int slot = pageFrom(); slot < pageTo(); slot++) {
            int i = tabs.get(slot);
            if (isHovering(grid.x(slot), grid.y(slot), BUTTON_SIZE, BUTTON_SIZE, mouseX, mouseY)
                    && menu.clickMenuButton(minecraft.player, i)) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_STONECUTTER_SELECT_RECIPE, 1.0F));
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, i);
                toolScroll = 0;
                traitScroll = 0;
                updateInfo();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** #1043: every cursor move while the stand is grabbed turns it, as upstream's does. */
    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        preview.mouseDragged(mouseX);
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        preview.mouseReleased();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (sidePanel.mouseScrolled(mouseX, mouseY, scrollY, imageHeight, menu.sideInventorySlotCount)) {
            return true;
        }
        int panelX = BASE_WIDTH + PANEL_GAP;
        if (isHovering(panelX, PANEL_TOP, InfoPanel.WIDTH, InfoPanel.HEIGHT, mouseX, mouseY)) {
            toolScroll = clampScroll(toolScroll - (int) Math.signum(scrollY), true, toolLines);
            return true;
        }
        if (isHovering(panelX, PANEL_TOP + InfoPanel.HEIGHT + PANEL_SPACING, InfoPanel.WIDTH, InfoPanel.HEIGHT, mouseX, mouseY)) {
            traitScroll = clampScroll(traitScroll - (int) Math.signum(scrollY), traitCaption != null, traitLines);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private int clampScroll(int value, boolean hasCaption, List<Component> lines) {
        return Math.clamp(value, 0, InfoPanel.maxScroll(font, InfoPanel.WIDTH, InfoPanel.HEIGHT, hasCaption, lines));
    }

    /**
     * Vanilla's anvil screen pattern: while the rename field has focus it eats the keystrokes, so the
     * inventory key doesn't close the screen mid-word, but Escape still does.
     */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (nameField == null) {
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        if (keyCode == InputConstants.KEY_ESCAPE) {
            minecraft.player.closeContainer();
            return true;
        }
        return nameField.keyPressed(keyCode, scanCode, modifiers) || nameField.canConsumeInput()
                || super.keyPressed(keyCode, scanCode, modifiers);
    }

    @SubscribeEvent
    static void registerScreen(RegisterMenuScreensEvent event) {
        event.register(ForgeweaveMenus.TOOL_STATION.get(), ToolStationScreen::new);
    }
}
