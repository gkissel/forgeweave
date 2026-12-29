package dev.gkissel.forgeweave.menu;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringUtil;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import dev.gkissel.forgeweave.advancement.ForgeweaveCriteriaTriggers;
import dev.gkissel.forgeweave.api.smithing.StationResult;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.PartItem;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.material.MaterialFamily;
import dev.gkissel.forgeweave.modifier.Embossing;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.Fortification;
import dev.gkissel.forgeweave.modifier.ModifierApplication;
import dev.gkissel.forgeweave.modifier.ModifierRecipe;
import dev.gkissel.forgeweave.planner.Blueprint;
import dev.gkissel.forgeweave.planner.BlueprintFill;
import dev.gkissel.forgeweave.menu.ToolStationTabs.Pos;
import dev.gkissel.forgeweave.menu.ToolStationTabs.Tab;

/**
 * The Tool Station's menu -- and the Tool Forge's, which is the same menu with {@link #isForge()}
 * set (issue #152): the tab-positioned input slots, an output slot, and the player's inventory, plus the
 * selected {@link ToolStationTabs.Tab} that decides where those input slots sit and what each one
 * accepts. Same "recompute output every broadcast, only consume on take" shape as
 * {@link dev.gkissel.forgeweave.menu.PartBuilderMenu}.
 *
 * <p>Assembly and repair (docs/SCOPE.md issues #10 and #11) share the same three input slots: which
 * recipe is running depends only on whether the first slot holds a head part or an assembled tool,
 * so the decision -- and the per-slot cost of taking the output -- lives entirely in
 * {@link ToolAssemblyRecipes}, unchanged by the tabs. All this class knows is "ask, show, and charge
 * what you're told".
 *
 * <h2>Tabs (issue #47)</h2>
 *
 * <p>The tab index is a synced {@link DataSlot} set from {@link #clickMenuButton} -- the vanilla
 * stonecutter/loom mechanism, the same one {@code StencilTableMenu} uses -- so the server is the
 * only writer and a dedicated server stays authoritative. Two things follow from it:
 *
 * <ul>
 *   <li><b>What each slot accepts.</b> {@link #accepts} reads the live tab, so the head slot takes
 *       only the selected tool's head part (or, on the repair tab, only an assembled tool) and shift-
 *       clicking obeys the same rule for free ({@code moveItemStackTo} consults {@code mayPlace}).
 *   <li><b>Where each slot is drawn.</b> {@link Slot#x}/{@link Slot#y} are final in modern
 *       Minecraft, so {@link #applyLayout} swaps the three input {@link Slot} objects for fresh ones
 *       at the tab's coordinates, keeping the same container, menu index and order. Positions are
 *       read only by the client's screen, but both sides rebuild identically -- the server from
 *       {@link #clickMenuButton}, the client from {@link #setData} when the data slot arrives -- so
 *       there is no third state to keep in sync.
 * </ul>
 *
 * <p>A tab switch deliberately leaves whatever is already in the slots alone: ejecting items on a
 * button press is how a menu loses a player's stack, and {@link ToolAssemblyRecipes} already refuses
 * to build anything from a mismatched set.
 *
 * <h2>Side inventory (issue #40's follow-up)</h2>
 *
 * <p>When the station has a qualifying neighbor ({@code ToolStationBlockEntity#findSideInventory}),
 * its {@link ResourceHandler} is exposed as extra slots after the output slot via {@link
 * SideInventorySlots#create} -- same shape as {@link CraftingStationMenu}'s own side panel; see that
 * class's javadoc for the client/server slot-count handshake.
 */
public class ToolStationMenu extends StationMenu {
    public static final int CONTAINER_SLOTS = 7;
    public static final int HEAD_SLOT = 0;
    public static final int BINDING_SLOT = 1;
    public static final int HANDLE_SLOT = 2;
    /**
     * The extra free slots on the repair/modify tab ({@link ToolStationTabs.Tab#slots}); a build tab
     * needs at most four. Issue #154 added the first two, upstream's 4th and 5th repair positions;
     * issue #248 added the third, upstream's 6th, because the full-parity embossing cost is a donor
     * part plus <em>four</em> reagents (three slime crystals and a gold block), which is one more
     * free slot than the #154 pair could hold.
     */
    public static final int EXTRA_SLOT_1 = 3;
    public static final int EXTRA_SLOT_2 = 4;
    public static final int EXTRA_SLOT_3 = 5;
    public static final int OUTPUT_SLOT = 6;
    /**
     * How many tab-positioned input slots the container has; the output slot is fixed. How many of
     * them the <em>selected</em> tab uses is {@code tab().slots().size()}, upstream's
     * {@code activeSlots} -- the rest are hidden and refuse everything.
     */
    public static final int INPUT_SLOTS = 6;

    /**
     * Where the output slot sits, and with it the panel arrow that points at it (issue #1043).
     *
     * <p>Upstream 1.12 {@code ContainerToolStation} puts its {@code SlotToolStationOut} at
     * {@code (124, 38)} and bakes the arrow into {@code toolstation.png} to its left. Upstream 1.20
     * moved both ten pixels left -- {@code TinkerStationContainerMenu}'s {@code LazyResultSlot} is at
     * {@code (114, 38)} and its own {@code tinker.png} carries the arrow and the 26x26 well at the
     * matching x -- to clear the armor and offhand slots it added down the panel's right edge. The
     * height never moved: both generations put the slot on row 38 with the arrow spanning y 38 to 52.
     *
     * <p>The maintainer asked for 1.20's placement (issue #1043), so the slot is 114 here and the
     * derived sheet's arrow and well were shifted the same ten pixels; that strip is now pixel-for-
     * pixel 1.20's own (NOTICE.md). Fixed for every tab, as it is upstream: no layout moves it,
     * whatever number of input slots the selected tool has.
     */
    public static final int OUTPUT_X = 114;
    public static final int OUTPUT_Y = 38;

    /** Vanilla's rename cap, and the same order of magnitude as upstream's 40-character field. */
    private static final int MAX_NAME_LENGTH = 50;

    /**
     * The craft cue every take from the output slot plays (parity audit T50, issue #481). Upstream
     * {@code ContainerToolStation#playCraftSound} plays its own {@code Sounds.saw} ({@code
     * little_saw.ogg}) at volume {@value #CRAFT_VOLUME} and pitch {@code 0.8 + 0.4 * random}, and
     * {@code ContainerToolForge} overrides it with vanilla's {@code BLOCK_ANVIL_USE} at volume
     * {@value #FORGE_CRAFT_VOLUME} and pitch {@code 0.95 + 0.2 * random}. Neither asks which recipe
     * ran -- assembly, repair, modify and rename all get the same cue.
     *
     * <p>The Forge's is upstream's actual sound. The Station's is a stand-in: upstream's sound
     * assets are CC-BY/CC0 rather than the MIT its code carries, and its own
     * {@code sounds/Credits.txt} attributes no author to {@code little_saw}, so shipping the asset
     * is a maintainer call (CLAUDE.md's Spartan Weaponry precedent for non-MIT material) rather than
     * something the 1.12-parity default settles (issue #566 holds that decision) -- the same call
     * issue #415 made for shocking and issue #495 for squeaky. {@code UI_STONECUTTER_TAKE_RESULT} is vanilla's own "took the output
     * of a cutting station" rasp, which is what this cue is; the volume and pitch spread are
     * upstream's and stay put if the asset ever lands.
     */
    private static final SoundEvent CRAFT_SOUND = SoundEvents.UI_STONECUTTER_TAKE_RESULT;
    private static final float CRAFT_VOLUME = 0.8F;
    private static final float CRAFT_PITCH_BASE = 0.8F;
    private static final float CRAFT_PITCH_SPREAD = 0.4F;
    private static final SoundEvent FORGE_CRAFT_SOUND = SoundEvents.ANVIL_USE;
    private static final float FORGE_CRAFT_VOLUME = 0.9F;
    private static final float FORGE_CRAFT_PITCH_BASE = 0.95F;
    private static final float FORGE_CRAFT_PITCH_SPREAD = 0.2F;

    /**
     * The tool-tab column's own geometry, mirrored from {@code client.ToolStationScreen} rather than
     * referenced: the menu package cannot depend on the client package, the same trade the info
     * panel width below already makes. Upstream's {@code GuiSideButtons} grid -- 18px buttons, 4px
     * spacing, {@code buttons.yOffset = beamC.h + buttonDecorationTop.h} = 9.
     */
    private static final int TAB_BUTTON_SIZE = 18;
    private static final int TAB_BUTTON_SPACING = 4;
    // Six since #678: the four armor tabs take the roster to 31, which five columns fold into
    // seven rows -- past the side panel's room below the column (ToolStationChromeLayoutTest).
    private static final int TAB_BUTTON_COLUMNS = 6;
    private static final int TAB_BUTTONS_Y = 9;

    /** Where the tool-tab column ends, so the side panel can start below it. */
    private static final int TAB_COLUMN_BOTTOM = TAB_BUTTONS_Y
            + tabRows() * TAB_BUTTON_SIZE + (tabRows() - 1) * TAB_BUTTON_SPACING;

    /**
     * ponytail: counted over the whole tab roster, so the side panel below sits at one fixed y at
     * both blocks even though a Tool Station's sidebar is two rows shorter since issue #336. Slot
     * coordinates are part of the menu's client/server contract; deriving them from an item tag to
     * close a cosmetic gap under a shorter column would put datapack state in that contract. Make it
     * per-block only if the gap actually reads as a bug in playtest.
     */
    private static int tabRows() {
        return (ToolStationTabs.TABS.size() + TAB_BUTTON_COLUMNS - 1) / TAB_BUTTON_COLUMNS;
    }

    /**
     * Side-panel layout (issue #40's follow-up, re-placed by issue #88).
     *
     * <p>This side inventory is a Forgeweave addition -- upstream's {@code GuiToolStation} has no
     * {@code GuiSideInventory} at all, so there is no upstream placement to copy. Issue #79 put it
     * on the right, past both info panels, because the station's left edge is taken by its tool-tab
     * column. That was sound in isolation and wrong in practice: it pushed the station's total
     * chrome to 536px against a window that vanilla only guarantees to be 320 wide, so the panel
     * was still 124px off the right edge at a 427px window and 18px off at 640.
     *
     * <p>It now goes where the Crafting Station's and Part Builder's do -- upstream's left-hand
     * {@code rightSide = false} placement -- but <em>below</em> the tab column rather than beside
     * it, which is what the collision actually required. That column is one row of buttons ending
     * at y {@value #TAB_COLUMN_BOTTOM}; the panel starts a {@link #SIDE_PANEL_GAP}px gap under it,
     * stacked on the same edge the way upstream's own modules stack via {@code yOffset}.
     *
     * <p>The move costs nothing horizontally, which is what makes it the right answer rather than a
     * trade: the tab column already reaches x -110, and the panel only needs -122, so total chrome
     * goes 536 -> 428px -- within 12px of the 416px the station occupies with no side panel at all.
     * It fits a 480px window outright, where the old placement needed 640 and still overflowed.
     *
     * <p>Vertically the panel now has less room than a full-height one, so tall neighbours shed rows
     * ({@code client.SideInventoryPanel#visibleRows}) instead of drawing out through the bottom.
     */
    private static final int SIDE_PANEL_GAP = 4;
    public static final int SIDE_PANEL_X = SideInventorySlots.LEFT_SLOT_X;
    public static final int SIDE_PANEL_Y = TAB_COLUMN_BOTTOM + SIDE_PANEL_GAP + SideInventorySlots.SLOT_INSET;

    private final Container container;
    private final ContainerLevelAccess access;
    private final HolderLookup.Provider registries;
    private final DataSlot selectedTab = DataSlot.standalone();
    /**
     * Whether this menu belongs to a Tool Forge rather than a Tool Station (issue #152). Fixed for
     * the life of the menu -- it is a property of the block that opened it -- so it rides the
     * open-menu payload rather than a {@link DataSlot}.
     */
    private final boolean forge;
    public final int sideInventorySlotCount;
    /** The side panel's own slots, kept so the client-side panel can lay them out and scroll them (issue #68). */
    public final List<SideInventorySlots.SideSlot> sideSlots;
    /**
     * Whose menu this is, so {@link #pushToolName} can send the rename field's text down to the
     * players standing at the same station -- upstream {@code ContainerToolStation} keeps the same
     * field for the same reason.
     */
    private final Player owner;
    private String toolName = "";
    /** What {@link #pushToolName} last sent {@link #owner}, so an unchanged name sends nothing. */
    private String pushedToolName = "";

    /**
     * Client-side: constructed from the open-menu packet, which carries the side-inventory slot
     * count, the tab row and the Tool Station/Tool Forge flag (issue #152).
     */
    public ToolStationMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf buf) {
        this(containerId, playerInventory, new SimpleContainer(CONTAINER_SLOTS), ContainerLevelAccess.NULL, null,
                buf.readVarInt(), StationGroup.STREAM_CODEC.decode(buf), buf.readBoolean());
    }

    /** Server-side: constructed by {@code ToolStationBlockEntity} with the block's real inventory and detected neighbor. */
    public ToolStationMenu(int containerId, Inventory playerInventory, Container container, ContainerLevelAccess access,
            @Nullable ResourceHandler<ItemResource> sideInventory, boolean forge) {
        this(containerId, playerInventory, container, access, sideInventory,
                sideInventory == null ? 0 : sideInventory.size(), groupAt(access), forge);
    }

    private ToolStationMenu(int containerId, Inventory playerInventory, Container container, ContainerLevelAccess access,
            @Nullable ResourceHandler<ItemResource> sideInventory, int sideInventorySlotCount, StationGroup stationGroup,
            boolean forge) {
        super(ForgeweaveMenus.TOOL_STATION.get(), containerId, stationGroup);
        checkContainerSize(container, CONTAINER_SLOTS);
        this.container = container;
        this.access = access;
        this.forge = forge;
        this.registries = playerInventory.player.level().registryAccess();
        this.sideInventorySlotCount = sideInventorySlotCount;
        this.owner = playerInventory.player;
        container.startOpen(playerInventory.player);

        addDataSlot(selectedTab);
        selectedTab.set(ToolStationTabs.REPAIR);
        // Upstream ContainerToolStation#syncWithOtherContainer: a station someone else already has
        // open hands the newcomer its typed name and tool selection, so both players work the one
        // shared output slot from the same state.
        peers().stream().findFirst().ifPresent(peer -> {
            this.toolName = peer.toolName;
            selectedTab.set(peer.selectedTab.get());
        });

        for (int i = 0; i < INPUT_SLOTS; i++) {
            Pos pos = position(tab(), i);
            addSlot(inputSlot(i, pos.x(), pos.y()));
        }
        addSlot(new OutputSlot(container, OUTPUT_SLOT, OUTPUT_X, OUTPUT_Y));

        this.sideSlots = SideInventorySlots.create(sideInventory, sideInventorySlotCount, SIDE_PANEL_X, SIDE_PANEL_Y);
        this.sideSlots.forEach(this::addSlot);
        layoutPlayerInventorySlots(playerInventory);
    }

    /**
     * The player's inventory sits 8px lower than a stock 166px-tall GUI's, because the Tool Station
     * panel is upstream's full 176x174 one (issue #47 restored the whole panel, chrome included,
     * where issue #43 had used a 176x166 crop of it).
     */
    private void layoutPlayerInventorySlots(Inventory playerInventory) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 92 + row * 18, Slot.Section.INVENTORY));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, 150, Slot.Section.HOTBAR));
        }
    }

    private Slot inputSlot(int index, int x, int y) {
        return new Slot(container, index, x, y, Slot.Section.INPUT) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return accepts(index, stack);
            }

            /**
             * Upstream's {@code activeSlots}: a build tab has no use for the repair tab's extra
             * reagent slots, so they are neither drawn nor clickable while one is selected. Nothing
             * can be stranded behind this -- {@link #returnUnusableInputs} hands back whatever a
             * slot held before the tab that hides it was selected.
             */
            @Override
            public boolean isActive() {
                return index < tab().slots().size();
            }
        };
    }

    /**
     * Where slot {@code index} sits on {@code tab}. Slots the tab doesn't use borrow its last
     * position; they are never drawn ({@code Slot#isActive}), so the value only has to be sane.
     */
    private static Pos position(Tab tab, int index) {
        List<Pos> positions = tab.slots();
        return positions.get(Math.min(index, positions.size() - 1));
    }

    /** What the currently selected tab lets the player put in slot {@code index}. */
    private boolean accepts(int index, ItemStack stack) {
        Tab tab = tab();
        if (tab.isRepair()) {
            // The repair tab is also the modify and emboss tab (issues #105, #154): its free slots
            // take the loaded tool's repair item, any modifier recipe's reagent, or an embossment's
            // donor part and reagents.
            return index == HEAD_SLOT
                    ? ToolAssemblyRecipes.isAssembled(stack)
                    : ToolAssemblyRecipes.isRepairItemFor(registries, container.getItem(HEAD_SLOT), stack)
                            || ModifierApplication.isReagent(registries, stack)
                            || Embossing.isReagent(registries, stack)
                            // #271: the sharpening kit and its flint. The kit is no longer an
                            // embossing donor (Embossing#isDonorPart -- it belongs to no tool), and
                            // the flint's recipe is skipped by ModifierApplication#recipeFor, so
                            // neither of the two clauses above would let it in.
                            || Fortification.isReagent(registries, stack);
        }
        // Since issue #155 the per-slot filter is the tab's own entry: M3's swords each take a
        // different guard as their extra part, and three of its weapons have no extra part at all,
        // in which case the surplus slots are inactive and accept nothing. Since issue #1081 a tab
        // can stand for a family of pieces, and then the filter is the union -- the armor tabs' first
        // slot takes any of the four platings, which is what decides the piece.
        return tab.acceptsPart(index, stack);
    }

    /** Whether this menu belongs to a Tool Forge; the screen reads it to pick its metal styling. */
    public boolean isForge() {
        return forge;
    }

    /**
     * The tab indices this block offers (issue #336) -- {@link ToolStationTabs#visible} for this
     * menu's block. The screen draws one sidebar button per entry, and {@link #clickMenuButton}
     * accepts nothing outside it.
     */
    public List<Integer> visibleTabs() {
        return ToolStationTabs.visible(forge);
    }

    /**
     * Why the loaded slots produce nothing, or {@code null} when there is nothing to say. Read by
     * the screen for the info panel: both answers below are resolved from synced data (the modifier
     * recipes are a datapack registry, the large-tool classification an item tag), so the client
     * reaches the same conclusion the server did and no extra payload is needed. The server stays
     * authoritative regardless -- it simply produces no output.
     *
     * <p>The large-tool refusal comes first because it is the harder stop: a large tool cannot be
     * built here at all, whereas a modifier rejection is about the particular reagents loaded.
     *
     * <p>Every answer below is upstream's <em>error</em> class ({@link Rejection#error}): each one
     * is a craft that was attempted and refused, which is what upstream throws as a
     * {@code TinkerGuiException} and {@code ContainerToolStation} hands to {@code error(...)}. The
     * one warning is {@link #wrongMaterialPart}, derived from the slots rather than from a failed
     * attempt -- see {@link Rejection}.
     */
    @Nullable
    public Rejection rejection() {
        Tab tab = tab();
        // #1081: on an armor tab the piece follows the plating, so the shapes this checks are the
        // resolved piece's rather than the family's representative.
        return rejection(registries, inputSlots(), forge,
                tab.isRepair() ? null : tab.resolve(slots.get(HEAD_SLOT).getItem()));
    }

    /**
     * {@link #rejection()} for any set of inputs, which is also what {@link PlayerlessSmithing} answers
     * a mod with.
     *
     * @param inputs   the tool or the first part, then the rest, in slot order
     * @param building what the inputs are meant to become, or {@code null} for work on a finished tool
     */
    @Nullable
    static Rejection rejection(HolderLookup.Provider registries, List<ItemStack> inputs, boolean forge,
            @Nullable ToolAssemblyRecipes.Entry building) {
        ItemStack tool = inputs.get(HEAD_SLOT);
        List<ItemStack> free = inputs.subList(HEAD_SLOT + 1, inputs.size());
        if (!forge && ToolAssemblyRecipes.isLargeToolHead(inputs)) {
            return Rejection.error(Component.translatable("gui.forgeweave.tool_station.needs_forge"));
        }
        // Content-family toggles ticket: a part that serves only families the server has switched
        // off. Sits with the large-tool refusal because it is the same kind of hard stop -- nothing
        // loaded into these slots can ever assemble here. Build loadouts only: an assembled tool in
        // the head slot is being repaired, modified or embossed, and an existing tool of an off
        // family keeps every one of those.
        if (!ToolAssemblyRecipes.isAssembled(tool)
                && inputs.stream().anyMatch(stack -> !ContentFamilies.gearEnabled(stack.getItem()))) {
            return Rejection.error(ContentFamilies.disabledMessage());
        }
        // Issue #1336: the same stop for a part of a switched-off material. Not on the repair tab
        // before its tool is in, where a part of that material may be there to repair one.
        if (!ToolAssemblyRecipes.isAssembled(tool) && (building != null || !tool.isEmpty())
                && inputs.stream().anyMatch(stack -> !ContentFamilies.partMaterialEnabled(stack))) {
            return Rejection.error(ContentFamilies.materialDisabledMessage());
        }
        // #378, upstream GuiToolStation:296-301: a part of the right shape whose material this world
        // has no definition for. Sits here because it is the same kind of hard stop as the one above
        // -- ToolAssemblyRecipes#assemble bails on exactly this and says nothing, so before #378 the
        // output slot simply stayed empty with the components panel showing every part satisfied.
        Component wrongMaterial = wrongMaterialPart(registries, inputs, building);
        if (wrongMaterial != null) {
            return Rejection.warning(wrongMaterial);
        }
        // Issue #1490: resolve() tries repair before everything below, so a loadout that repairs has
        // nothing to refuse. A cobalt ingot repairs a cobalt pickaxe and is also the Melee Protection
        // reagent, which is armor only, and the panel used to print that refusal beside the output.
        if (ToolAssemblyRecipes.isAssembled(tool)
                && ToolAssemblyRecipes.resolveRepair(registries, tool, free, forge).isPresent()) {
            return null;
        }
        // #264: a part exchange refused for shape, material or durability explains itself. Checked
        // before embossing because an exchange loadout (tool + parts only) is never an embossing one.
        Component exchange = ToolAssemblyRecipes.resolveExchange(registries, tool, free, forge)
                .map(ToolAssemblyRecipes.Exchange::rejection)
                .orElse(null);
        if (exchange != null) {
            return Rejection.error(exchange);
        }
        Component embossing = Embossing.resolve(registries, tool, free)
                .map(Embossing.Outcome::rejection)
                .orElse(null);
        if (embossing != null) {
            // #154: "already embossed" outranks anything the reagents also mean.
            return Rejection.error(embossing);
        }
        // #271: same position and same reason as embossing above -- a fortification loadout is never
        // a generic modifier one, and "already fortified with this material" outranks anything the
        // flint would otherwise be read as. Mirrors resolve()'s own ordering, which is what keeps the
        // message and the missing output explaining the same thing.
        Component fortification = Fortification.resolve(registries, tool, free)
                .map(Fortification.Outcome::rejection)
                .orElse(null);
        if (fortification != null) {
            return Rejection.error(fortification);
        }
        return ModifierApplication.resolve(registries, tool, free)
                .map(ModifierApplication.Outcome::rejection)
                .map(Rejection::error)
                .orElse(null);
    }

    /**
     * Upstream {@code GuiToolStation:296-301}: on a build tab, a slot holding the part that slot
     * wants but made of a material no loaded datapack defines. That is precisely the case
     * {@code ToolAssemblyRecipes#assemble} gives up on (its {@code lookupMaterial} comes back empty,
     * as does {@code resolveAssembly} for a part carrying no material component at all), so without
     * this the station refuses silently.
     *
     * <p>Only build tabs, as upstream: the repair tab's free slots take reagents and embossing
     * donors, whose own resolvers already explain themselves.
     */
    @Nullable
    private static Component wrongMaterialPart(HolderLookup.Provider registries, List<ItemStack> inputs,
            @Nullable ToolAssemblyRecipes.Entry building) {
        if (building == null) {
            return null;
        }
        for (int i = 0; i < building.slotCount(); i++) {
            ItemStack stack = inputs.get(i);
            // "Right part, wrong material" is upstream's exact shape (`pmt.isValidItem` passing while
            // `pmt.isValid` fails); anything else in the slot is the components list's business.
            if (stack.is(building.part(i)) && PartItem.hasUnusableMaterial(registries, stack)) {
                return Component.translatable("gui.forgeweave.tool_station.wrong_material_part");
            }
        }
        return null;
    }

    /** Every input slot, in slot order -- what the large-tool refusal looks at (issue #157). */
    private List<ItemStack> inputSlots() {
        List<ItemStack> stacks = new ArrayList<>(INPUT_SLOTS);
        for (int i = 0; i < INPUT_SLOTS; i++) {
            stacks.add(slots.get(i).getItem());
        }
        return stacks;
    }

    /** Every input slot except the tool's, in slot order -- what an embossment is matched against. */
    private List<ItemStack> freeSlotContents() {
        List<ItemStack> stacks = new ArrayList<>(INPUT_SLOTS - 1);
        for (int i = HEAD_SLOT + 1; i < INPUT_SLOTS; i++) {
            stacks.add(slots.get(i).getItem());
        }
        return stacks;
    }

    /** The selected tab; the screen reads it to pick the sidebar highlight, icons and info text. */
    public Tab tab() {
        return ToolStationTabs.get(selectedTab.get());
    }

    public int getSelectedTab() {
        return selectedTab.get();
    }

    /** The current contents of the rename field, so the screen can restore it on reopen. */
    public String getToolName() {
        return toolName;
    }

    /**
     * What the rename box should read after a tick, or empty to leave the player's typing alone
     * (issue #597). Pure, and here rather than in the screen so it can be unit-tested -- the
     * unit-test classpath has no Minecraft client.
     *
     * <p>Vanilla's anvil is the model: {@code AnvilScreen#onNameChanged} writes the typed text into
     * its own menu <em>before</em> sending it up, so the menu a screen polls already agrees with the
     * box and the poll only ever fires for a name that arrived from somewhere else. Issue #443 made
     * this station's name shared across the players standing at it but left the typing path
     * server-only: the client mirror never saw the keystroke, so the screen compared the menu's stale
     * name against a "last sent" string only it updated, read the disagreement as another player's
     * rename, and forced the box back one character behind the typist.
     *
     * <p>Comparing against the box's own text rather than a separately tracked "last sent" string is
     * what keeps that from coming back -- there is one piece of state to keep honest, not two.
     */
    public static Optional<String> renameFieldUpdate(String menuName, String fieldText) {
        return menuName.equals(fieldText) ? Optional.empty() : Optional.of(menuName);
    }

    /**
     * Renames the assembled output, like a vanilla anvil: the name is applied to the freshly built
     * stack in {@link #updateResult}, so it travels to the client on the ordinary slot-sync packet
     * and there is nothing extra to keep consistent. Reached from the screen's text field over
     * {@link RenameStationItemPayload}, and validated here because that payload is player input.
     *
     * <p>Also called on the client mirror, by the screen, for the keystroke it is about to send up
     * (issue #597) -- the same order vanilla's {@code AnvilScreen} uses. Everything below is a no-op
     * there: {@link #updateResult} and {@link #peers} both bail on {@code ContainerLevelAccess.NULL},
     * and {@link #pushToolName} needs a {@link ServerPlayer}.
     */
    public void setToolName(String name) {
        String filtered = StringUtil.filterText(name);
        String capped = filtered.length() > MAX_NAME_LENGTH ? filtered.substring(0, MAX_NAME_LENGTH) : filtered;
        if (capped.equals(toolName)) {
            return;
        }
        this.toolName = capped;
        // No echo back to whoever typed it: their field already reads this, and a round trip would
        // fight a fast typist's cursor. Upstream ToolStationTextPacket does echo to the sender.
        this.pushedToolName = capped;
        broadcastChanges();
        // Upstream ToolStationTextPacket#handleServerSafe: the typed text goes back out to everyone
        // else at this station. Their own broadcast pushes it on, seeing the name it last sent go
        // stale.
        for (ToolStationMenu peer : peers()) {
            peer.toolName = capped;
            peer.broadcastChanges();
        }
    }

    /**
     * Sends the rename field's text down to this menu's own player when it has changed behind their
     * back -- a peer typing ({@link #setToolName}), or this menu seeding itself from a peer when it
     * opened. Everything else about a rename already rides the shared output slot.
     *
     * <p>The channel check is {@code StationMenuHost#open}'s, for its reason (issue #101): a
     * GameTest's mock {@code ServerPlayer} has a connection that never negotiated the mod's payload
     * channel, and sending down it throws rather than degrading.
     */
    private void pushToolName() {
        if (pushedToolName.equals(toolName)) {
            return;
        }
        pushedToolName = toolName;
        if (owner instanceof ServerPlayer serverPlayer && !serverPlayer.isFakePlayer()
                && NetworkRegistry.hasChannel(serverPlayer.connection, RenameStationItemPayload.TYPE.id())) {
            PacketDistributor.sendToPlayer(serverPlayer, new RenameStationItemPayload(containerId, toolName));
        }
    }

    /**
     * Every other menu open on this same station -- upstream's {@code BaseContainer#sameGui}, which
     * compares the tile. Comparing the {@link Container} instance is the same test: a station's menus
     * are all built over the one inventory its block entity owns, and it is the only thing the client
     * mirror does <em>not</em> share, so this is empty client-side and no side check is needed.
     */
    private List<ToolStationMenu> peers() {
        return access.evaluate((level, pos) -> level.players().stream()
                        .map(player -> player.containerMenu)
                        .filter(menu -> menu != this && menu instanceof ToolStationMenu peer && peer.container == container)
                        .map(ToolStationMenu.class::cast)
                        .toList())
                .orElse(List.of());
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (super.clickMenuButton(player, id)) {
            return true; // a station-group tab (issue #78), handled by StationMenu
        }
        // #336: a Tool Station refuses the Tool Forge tier's tabs outright, not just by not drawing
        // their buttons -- the id arrives over the wire, so the sidebar is not the gate.
        if (!visibleTabs().contains(id)) {
            return false;
        }
        selectedTab.set(id);
        returnUnusableInputs(player);
        applyLayout();
        updateResult();
        // Upstream ToolStationSelectionPacket / ContainerToolStation#syncWithOtherContainer: the tool
        // selection is station state, not per-player -- everyone standing here works one set of
        // slots, so they have to be looking at the same layout. The peers' own DataSlot update rides
        // their next broadcast; their inputs are the same container, already returned above.
        for (ToolStationMenu peer : peers()) {
            peer.selectedTab.set(id);
            peer.applyLayout();
        }
        return true;
    }

    /**
     * Hands back whatever sits in a slot the newly selected tab doesn't have (issue #154, which gave
     * the repair tab two slots a build tab lacks). A tab switch still leaves the slots both tabs
     * share alone -- ejecting those on a button press is how a menu loses a player's stack -- but a
     * slot that is about to become invisible has to give its contents back or they are gone.
     */
    private void returnUnusableInputs(Player player) {
        if (access == ContainerLevelAccess.NULL) {
            return; // client mirror: the server moves the items and the result syncs back down.
        }
        for (int i = tab().slots().size(); i < INPUT_SLOTS; i++) {
            ItemStack stranded = container.getItem(i);
            if (stranded.isEmpty()) {
                continue;
            }
            container.setItem(i, ItemStack.EMPTY);
            if (!player.getInventory().add(stranded)) {
                player.drop(stranded, false, Prediction.SERVER_ONLY);
            }
        }
    }

    /**
     * The one-click assembly plan for {@code blueprint} against this station's slots and
     * {@code inventory} (issue #1240), or empty when this block cannot build that tool at all -- a
     * Tool Station asked for a Tool Forge-tier tool, or a gear family or material group switched off. Read on both sides:
     * the screen marks the parts still missing, the server acts on it in {@link #fillFromBlueprint}.
     */
    public Optional<BlueprintFill> blueprintFill(Blueprint blueprint, List<ItemStack> inventory) {
        Optional<ToolAssemblyRecipes.Entry> found = blueprint.entry();
        if (found.isEmpty() || !visibleTabs().contains(ToolStationTabs.indexOfTool(found.get().tool().get()))
                || !ContentFamilies.toolEnabled(found.get())
                || !blueprint.materials().stream().allMatch(MaterialFamily::materialEnabled)) {
            return Optional.empty();
        }
        ToolAssemblyRecipes.Entry entry = found.get();
        List<Predicate<ItemStack>> wanted = new ArrayList<>(entry.slotCount());
        List<ItemStack> station = new ArrayList<>(entry.slotCount());
        for (int i = 0; i < entry.slotCount(); i++) {
            PartItem part = entry.part(i);
            Identifier material = blueprint.materials().get(i);
            wanted.add(stack -> stack.is(part) && material.equals(stack.get(ForgeweaveDataComponents.MATERIAL.get())));
            station.add(container.getItem(i));
        }
        return Optional.of(BlueprintFill.plan(wanted, station, inventory));
    }

    /**
     * One-click assembly (issue #1240): selects the blueprint's tab and moves one of each planned
     * part from {@code player}'s inventory into its slot, handing back whatever sat there instead.
     * All or nothing -- with any part missing, nothing moves -- and every check is redone here,
     * because the request arrives over the wire ({@link FillBlueprintPayload}).
     *
     * @return the station slots that still need a part; empty when the fill went through
     */
    public List<Integer> fillFromBlueprint(Player player, Blueprint blueprint) {
        Inventory inventory = player.getInventory();
        Optional<BlueprintFill> planned = blueprintFill(blueprint, inventory.getNonEquipmentItems());
        if (planned.isEmpty()) {
            return List.of(HEAD_SLOT); // nothing here builds it; the screen never offers this
        }
        BlueprintFill fill = planned.get();
        if (!fill.complete()) {
            return fill.missing();
        }
        clickMenuButton(player, ToolStationTabs.indexOfTool(blueprint.entry().orElseThrow().tool().get()));
        List<ItemStack> parts = new ArrayList<>(fill.moves().size());
        for (BlueprintFill.Move move : fill.moves()) {
            parts.add(inventory.getNonEquipmentItems().get(move.from()).split(1));
        }
        for (int slot : fill.clear()) {
            ItemStack displaced = container.getItem(slot);
            container.setItem(slot, ItemStack.EMPTY);
            if (!inventory.add(displaced)) {
                player.drop(displaced, false, Prediction.SERVER_ONLY);
            }
        }
        for (int i = 0; i < parts.size(); i++) {
            container.setItem(fill.moves().get(i).to(), parts.get(i));
        }
        broadcastChanges();
        return List.of();
    }

    /** Client side: the tab arrives as a data-slot update, and the layout follows it. */
    @Override
    public void setData(int id, int data) {
        super.setData(id, data);
        applyLayout();
    }

    /** Rebuilds the input slots at the selected tab's coordinates (see the class javadoc). */
    private void applyLayout() {
        Tab tab = tab();
        for (int i = 0; i < INPUT_SLOTS; i++) {
            Pos pos = position(tab, i);
            Slot slot = inputSlot(i, pos.x(), pos.y());
            slot.index = i;
            slots.set(i, slot);
        }
    }

    @Override
    public void broadcastChanges() {
        updateResult();
        super.broadcastChanges();
        pushToolName();
    }

    private void updateResult() {
        if (access == ContainerLevelAccess.NULL) {
            return; // client: the server pushes slot contents down instead of computing locally.
        }
        ItemStack output = resolve().map(ToolAssemblyRecipes.Result::output).orElse(ItemStack.EMPTY);
        if (!output.isEmpty() && !toolName.isBlank()) {
            output.set(DataComponents.CUSTOM_NAME, Component.literal(toolName));
        }
        slots.get(OUTPUT_SLOT).set(output);
    }

    private Optional<ToolAssemblyRecipes.Result> resolve() {
        ItemStack head = slots.get(HEAD_SLOT).getItem();
        return ToolAssemblyRecipes.resolve(registries, head, freeSlotContents(), forge)
                .or(() -> renameOnly(head));
    }

    /**
     * Upstream {@code ContainerToolStation#renameTool}: renaming is a recipe in its own right, last
     * in the chain before assembly, so a tool sitting alone in the head slot with a name typed in the
     * field produces a renamed copy at the cost of that one tool. {@link #updateResult} stamps the
     * name on, exactly as it does for every other recipe's output.
     *
     * <p>Lives here rather than in {@link ToolAssemblyRecipes} because the typed name is menu state,
     * not slot state -- the only input of any recipe here that does not come out of the container.
     *
     * <p>Two guards, both upstream's. The name must differ from what the tool already shows, or
     * every loaded tool would sit behind a pointless output; and nothing may have been refused,
     * because upstream never reaches {@code renameTool} when {@code modifyTool} and friends threw --
     * without this a rejected modifier loadout would quietly hand back a rename instead of the
     * refusal {@link #rejection} is showing.
     */
    private Optional<ToolAssemblyRecipes.Result> renameOnly(ItemStack head) {
        if (toolName.isBlank()
                || !ToolAssemblyRecipes.isAssembled(head)
                || head.getHoverName().getString().equals(toolName)
                || rejection() != null) {
            return Optional.empty();
        }
        return Optional.of(ToolAssemblyRecipes.Result.of(StationResult.Action.MODIFY, head.copy(), 1));
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stackInSlot = slot.getItem();
        ItemStack result = stackInSlot.copy();
        int sideEnd = CONTAINER_SLOTS + sideInventorySlotCount;
        int playerInvEnd = sideEnd + 36;

        // Destination order is upstream 1.12's ContainerMultiModule#transferStackInSlot (issue #722);
        // each leg runs even after a partial move, and only a fully untouched stack is a no-op. The
        // per-slot filters live in mayPlace, which moveItemStackTo already consults, so the selected
        // tab decides where (and whether) a stack lands in the input slots.
        // Maintainer deviation (#722): upstream first tops up stacks the side chest already holds;
        // here the player inventory always comes before the chest, even for a matching stack.
        boolean moved;
        if (index < CONTAINER_SLOTS) { // inputs/output -> player inventory, then side chest
            moved = moveItemStackTo(stackInSlot, sideEnd, playerInvEnd, true)
                    | moveItemStackTo(stackInSlot, CONTAINER_SLOTS, sideEnd, false);
        } else if (index < sideEnd) { // side inventory -> input slots, then player inventory
            moved = moveItemStackTo(stackInSlot, HEAD_SLOT, INPUT_SLOTS, false)
                    | moveItemStackTo(stackInSlot, sideEnd, playerInvEnd, false);
        } else { // player inventory -> input slots, then side inventory
            moved = moveItemStackTo(stackInSlot, HEAD_SLOT, INPUT_SLOTS, false)
                    | moveItemStackTo(stackInSlot, CONTAINER_SLOTS, sideEnd, false);
        }
        if (!moved) {
            return ItemStack.EMPTY;
        }

        if (stackInSlot.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (stackInSlot.getCount() == result.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(player, stackInSlot);
        return result;
    }

    /**
     * Upstream's {@code playCraftSound}, at the same point in {@code onTakeOutput}: after the inputs are
     * consumed, once per take. See {@link #CRAFT_SOUND}.
     */
    static void playCraftSound(Level level, BlockPos pos, SoundSource source, boolean forge) {
        RandomSource random = level.getRandom();
        level.playSound(null, pos, forge ? FORGE_CRAFT_SOUND : CRAFT_SOUND, source,
                forge ? FORGE_CRAFT_VOLUME : CRAFT_VOLUME,
                forge ? FORGE_CRAFT_PITCH_BASE + FORGE_CRAFT_PITCH_SPREAD * random.nextFloat()
                        : CRAFT_PITCH_BASE + CRAFT_PITCH_SPREAD * random.nextFloat());
    }

    @Override
    public boolean stillValid(Player player) {
        // The flag came from the block entity at exactly this position, so naming one block is
        // enough -- there is no state in which one of these two menus is open over the other block.
        Block block = forge ? ForgeweaveBlocks.TOOL_FORGE.get() : ForgeweaveBlocks.TOOL_STATION.get();
        return stillValid(access, player, block);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        container.stopOpen(player);
    }

    private final class OutputSlot extends Slot {
        OutputSlot(Container container, int index, int x, int y) {
            super(container, index, x, y, Section.RESULT);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public void onTake(Player player, ItemStack stack) {
            // Recomputed rather than remembered from updateResult(): the inputs haven't changed
            // since the output was built, and a stateless read can't go stale.
            if (player instanceof ServerPlayer serverPlayer) {
                grantAdvancements(serverPlayer, stack);
                grantVanillaStoryAdvancements(serverPlayer, stack);
            }
            // #813: a part exchange bumps a part out of the tool; read before consume() below shrinks
            // the free slots out from under it, same "read live slots before they're spent" shape as
            // resolve() itself.
            Optional<ToolAssemblyRecipes.Result> crafted = resolve();
            List<ItemStack> displacedParts = crafted.map(ToolAssemblyRecipes.Result::returned).orElse(List.of());
            // #1106 -- "part exchange". Asked of the action and not of the displaced parts, which are
            // empty when the swap uses the old part up.
            if (crafted.filter(result -> result.action() == StationResult.Action.SWAP_PARTS).isPresent()
                    && player instanceof ServerPlayer exchanger) {
                ForgeweaveCriteriaTriggers.PART_EXCHANGED.get().trigger(exchanger);
            }
            crafted.ifPresent(result -> {
                List<Integer> used = result.slotsUsed();
                for (int i = 0; i < used.size(); i++) {
                    consume(i, used.get(i));
                }
            });
            // Server-authoritative, like returnUnusableInputs: the client mirror predicts nothing here
            // and gets the result over the ordinary slot/inventory sync instead.
            if (access != ContainerLevelAccess.NULL) {
                for (ItemStack part : displacedParts) {
                    if (!player.getInventory().add(part)) {
                        player.drop(part, false, Prediction.SERVER_ONLY);
                    }
                }
            }
            // Server side only: with no excluded player this reaches everyone in range, so a client that
            // played it too would hear the cue twice.
            if (!player.level().isClientSide()) {
                playCraftSound(player.level(), player.blockPosition(), SoundSource.PLAYERS, forge);
            }
            super.onTake(player, stack);
        }

        /**
         * The M2/M3 advancement chain's four hooks that fire from this station (docs/SCOPE.md issues
         * #110, #166) -- forge and large tool are the chain's other two steps, but "forge" needs no
         * hook (owning a Tool Forge, same {@code hasItems} idiom {@code ForgeweaveAdvancementProvider}'s
         * root uses) and "large tool" is the assembly branch below. Every check here re-resolves from
         * the current slots rather than remembering a result, same reasoning as this class's other
         * rejection/result reads.
         */
        private void grantAdvancements(ServerPlayer player, ItemStack taken) {
            ItemStack head = slots.get(HEAD_SLOT).getItem();

            // #110 -- "first modifier"; #166 -- "combat modifier", alongside it. Only when
            // ModifierApplication actually resolves an application from the current slots, the same
            // check rejection() uses to decide whether there's a rejection to report at all.
            if (ModifierApplication.resolve(registries, head, freeSlotContents())
                    .map(ModifierApplication.Outcome::output)
                    .filter(output -> !output.isEmpty())
                    .isPresent()) {
                ForgeweaveCriteriaTriggers.FIRST_MODIFIER.get().trigger(player);
                // #1106 -- "every slot spent": the tool as taken, not the tool as it went in, so the
                // application that spends the last slot is what grants it.
                if (ForgeweaveModifiers.freeSlots(taken) <= 0) {
                    ForgeweaveCriteriaTriggers.MODIFIER_SLOTS_FILLED.get().trigger(player);
                }
                // Every free slot, not first-match: since issue #340 a craft can land several
                // modifiers at once, and a combat one in any slot still counts.
                if (freeSlotContents().stream()
                        .flatMap(stack -> ModifierApplication.recipeFor(registries, stack).stream())
                        .map(ModifierRecipe::modifier)
                        .anyMatch(ForgeweaveModifiers::isCombatModifier)) {
                    ForgeweaveCriteriaTriggers.COMBAT_MODIFIER_APPLIED.get().trigger(player);
                }
            }

            // #166 -- "emboss": Embossing#resolve is the same check rejection() uses.
            if (Embossing.resolve(registries, head, freeSlotContents())
                    .map(Embossing.Outcome::output)
                    .filter(output -> !output.isEmpty())
                    .isPresent()) {
                ForgeweaveCriteriaTriggers.FIRST_EMBOSSMENT.get().trigger(player);
            }

            // #166 -- "large tool": only on a fresh assembly -- the head slot holding a part rather
            // than an already-assembled tool, ToolAssemblyRecipes#resolve's own assembly-vs-repair
            // discriminator -- and only when the resolved tool is one ToolAssemblyRecipes#LARGE_TOOLS
            // gates to the Tool Forge.
            if (!ToolAssemblyRecipes.isAssembled(head)) {
                resolve().map(ToolAssemblyRecipes.Result::output)
                        .flatMap(ToolAssemblyRecipes::entryFor)
                        .filter(ToolAssemblyRecipes::isLargeTool)
                        .ifPresent(entry -> ForgeweaveCriteriaTriggers.LARGE_TOOL_ASSEMBLED.get().trigger(player));
                // #1106 -- "first tool". The same fresh-assembly gate, minus the large-tool filter
                // and minus armor, which has its own branch of the tree keyed off owning the pieces.
                resolve().map(ToolAssemblyRecipes.Result::output)
                        .filter(output -> !(output.getItem() instanceof ArmorPieceItem))
                        .ifPresent(output -> ForgeweaveCriteriaTriggers.TOOL_ASSEMBLED.get().trigger(player));
            } else if (ToolAssemblyRecipes.resolveRepair(registries, head, freeSlotContents(), forge).isPresent()) {
                // #1106 -- "repair". resolve() tries repair first on an assembled tool, so a repair
                // that resolves is the outcome this take produced.
                ForgeweaveCriteriaTriggers.TOOL_REPAIRED.get().trigger(player);
            }
        }

        /**
         * T49 (parity audit 2026-08-18, docs/research/parity-audit-2026-08-18.md §3): upstream
         * {@code AchievementEvents#onCraft} grants vanilla {@code story/upgrade_tools}/{@code
         * story/iron_tools} whenever {@code SlotToolStationOut#onTake} fires -- unconditionally, so a
         * repair, rename or modifier application that still leaves a qualifying pickaxe in the output
         * slot re-fires the check too. That is harmless: {@link #grantVanillaAdvancement} only ever
         * grants remaining criteria, so a tool that already earned the advancement is a no-op.
         *
         * <p>Upstream's gate is {@code item instanceof Pickaxe}, which is exactly {@code Pickaxe} and
         * its one subclass {@code Hammer} -- upstream's other harvest tools (Shovel/Excavator,
         * Hatchet/LumberAxe, Kama/Scythe) extend {@code AoeToolCore} instead and never grant these.
         * Forgeweave ships both halves of that pair under those exact names, so {@link
         * ForgeweaveItems#TOOL_PICKAXE}/{@link ForgeweaveItems#TOOL_HAMMER} are the 1:1 gate; every
         * other HARVEST-category tool (mattock, kama, excavator, lumberaxe, scythe, vein hammer) is
         * refused here precisely as upstream refuses it, tier notwithstanding.
         *
         * <p>Upstream's threshold is its own numeric {@code HeadMaterialStats.harvestLevel} ({@code
         * TagUtil.getToolStats(stack).harvestLevel > 0} for upgrade_tools, {@code > 1} for iron_tools;
         * {@code HarvestLevels.STONE = 0} is upstream's floor, so only an IRON-harvestLevel-or-better
         * head crosses the first gate and DIAMOND-or-better the second). Forgeweave carries tier as
         * vanilla {@code incorrect_for_*_tool} tags rather than that numeric field (CONTEXT.md), but
         * {@code ForgeweaveModifiers#TIER_TAGS}'s ladder index is calibrated 1:1 to those same
         * {@code HarvestLevels} numbers by design (issue #433's javadoc), so the >0/>1 thresholds carry
         * over unchanged as tier index &gt;=1 ("stone" tag) and &gt;=2 ("iron" tag).
         */
        private void grantVanillaStoryAdvancements(ServerPlayer player, ItemStack output) {
            if (!(output.is(ForgeweaveItems.TOOL_PICKAXE.get()) || output.is(ForgeweaveItems.TOOL_HAMMER.get()))) {
                return;
            }
            int tierIndex = currentTierIndex(output);
            if (tierIndex >= 1) {
                grantVanillaAdvancement(player, "story/upgrade_tools");
            }
            if (tierIndex >= 2) {
                grantVanillaAdvancement(player, "story/iron_tools");
            }
        }

        /** As {@code ToolTooltip#effectiveTierTag}: the stack's live deny-drops rule, read for its ladder index rather than its tag. */
        private static int currentTierIndex(ItemStack stack) {
            Tool component = stack.get(DataComponents.TOOL);
            if (component == null) {
                return -1;
            }
            for (Tool.Rule rule : component.rules()) {
                if (rule.speed().isEmpty()) {
                    return ForgeweaveModifiers.tierIndexOf(rule.blocks());
                }
            }
            return -1;
        }

        /** Upstream {@code AchievementEvents#grantAdvancement}: every remaining criterion, once. */
        private static void grantVanillaAdvancement(ServerPlayer player, String path) {
            AdvancementHolder holder = player.level().getServer().getAdvancements()
                    .get(Identifier.withDefaultNamespace(path));
            if (holder == null) {
                return;
            }
            AdvancementProgress progress = player.getAdvancements().getOrStartProgress(holder);
            if (!progress.isDone()) {
                for (String criterion : progress.getRemainingCriteria()) {
                    player.getAdvancements().award(holder, criterion);
                }
            }
        }

        private void consume(int slotIndex, int count) {
            if (count > 0) {
                slots.get(slotIndex).remove(count);
                slots.get(slotIndex).setChanged();
            }
        }
    }
}
