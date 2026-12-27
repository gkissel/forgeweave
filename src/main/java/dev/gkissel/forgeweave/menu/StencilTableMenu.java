package dev.gkissel.forgeweave.menu;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;

import dev.gkissel.forgeweave.api.tool.PartDefinition;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * The Stencil Table's menu (docs/SCOPE.md M1 issue #44): a blank-pattern input slot, an output
 * slot, and a fixed selection of the five part patterns. Selecting one (via {@link
 * #clickMenuButton}) determines what the output slot shows; taking the output consumes one item
 * from the input slot -- which is a blank pattern, or an already-stamped one when {@code
 * reuseStencils} is on ({@link #isValidInput}, issue #276), matching upstream 1.12's ({@code
 * ContainerStencilTable}/{@code SlotStencil}/{@code TileStencilTable}, NOTICE.md). Unlike upstream,
 * where each material variant of a part is its own registered stencil-table candidate (per-material
 * patterns), Forgeweave's five part patterns are plain, material-less items (ADR-0002-adjacent
 * design: see {@code ForgeweaveItems}), so the candidate list here is simply {@link #PATTERNS} --
 * no dynamic registry, no custom network packet. The selection index is a synced {@link DataSlot}
 * set from {@link #clickMenuButton}, exactly the vanilla stonecutter/loom mechanism ({@code
 * StonecutterMenu#clickMenuButton}) the screen's button clicks route through.
 *
 * <p>When a Pattern Chest is adjacent ({@code StencilTableBlockEntity#findSideInventory}, issue
 * #306), its {@link ResourceHandler} is exposed as extra slots after the output slot via {@link
 * SideInventorySlots#create} -- same shape as {@link PartBuilderMenu}/{@link CraftingStationMenu}'s
 * own side panels, except this one sits on the station's <em>right</em> (upstream's {@code
 * ContainerStencilTable} builds its {@code DynamicChestInventory} with {@code rightSide = true},
 * unlike those two, because the Stencil Table's own pattern-selection buttons already occupy the
 * left). {@link #quickMoveStack} also shift-clicks a stamped pattern straight into the chest when
 * one is attached (upstream {@code ContainerStencilTable#transferStackInSlot}).
 */
public class StencilTableMenu extends StationMenu {
    public static final int CONTAINER_SLOTS = 2;
    public static final int INPUT_SLOT = 0;
    public static final int OUTPUT_SLOT = 1;

    /** The Stencil Table's own 176x166 background, matching every other station's panel size. */
    private static final int PANEL_WIDTH = 176;

    /** Side-panel layout (issue #306): the panel's first slot, on the station's right edge. */
    public static final int SIDE_PANEL_X = SideInventorySlots.rightSlotX(PANEL_WIDTH);
    public static final int SIDE_PANEL_Y = SideInventorySlots.SLOT_Y;

    /**
     * Fixed, ordered candidate list for the selection buttons (docs/SCOPE.md M1 issue #44 brief: "the
     * five part patterns"; M3 issue #151 adds the roster's 17 more -- the sidebar grid in {@code
     * StencilTableScreen} sizes itself off {@link #PATTERNS}' length, so no layout change was needed).
     *
     * <p>Issue #989/#1044 is the one exception: {@code PATTERN_WAR_MACE_HEAD} is deliberately not in
     * this list -- see the omission's own comment below.
     *
     * <p>Issue #1066 appends every pattern another mod registered through
     * {@code api.tool.ForgeweaveTools} after the shipped ones, so no button a player has learned the
     * position of moves. The element type widened from {@code DeferredItem} to plain
     * {@link Supplier} in the same change, since an addon's pattern is held by whatever its own
     * registry hands out.
     */
    public static final List<Supplier<? extends Item>> PATTERNS = withRegistered(List.of(
            ForgeweaveItems.PATTERN_PICKAXE_HEAD,
            ForgeweaveItems.PATTERN_SHOVEL_HEAD,
            ForgeweaveItems.PATTERN_AXE_HEAD,
            ForgeweaveItems.PATTERN_TOOL_BINDING,
            ForgeweaveItems.PATTERN_TOOL_HANDLE,
            ForgeweaveItems.PATTERN_SWORD_BLADE,
            ForgeweaveItems.PATTERN_WIDE_GUARD,
            ForgeweaveItems.PATTERN_HAND_GUARD,
            ForgeweaveItems.PATTERN_CROSS_GUARD,
            ForgeweaveItems.PATTERN_SIGN_PLATE,
            ForgeweaveItems.PATTERN_PAN,
            ForgeweaveItems.PATTERN_KNIFE_BLADE,
            ForgeweaveItems.PATTERN_LARGE_SWORD_BLADE,
            ForgeweaveItems.PATTERN_TOUGH_TOOL_ROD,
            ForgeweaveItems.PATTERN_TOUGH_BINDING,
            ForgeweaveItems.PATTERN_LARGE_PLATE,
            ForgeweaveItems.PATTERN_HAMMER_HEAD,
            ForgeweaveItems.PATTERN_EXCAVATOR_HEAD,
            ForgeweaveItems.PATTERN_SCYTHE_HEAD,
            ForgeweaveItems.PATTERN_KAMA_HEAD,
            ForgeweaveItems.PATTERN_BROAD_AXE_HEAD,
            ForgeweaveItems.PATTERN_VEIN_HAMMER_HEAD,
            // #989 first pulled the war mace head pattern out of this list; #1044 retired the
            // pattern route entirely -- the part is cast only now (menu.PartBuilderRecipes has no
            // Entry for it either), so there is no world in which stamping a blank here should work.
            ForgeweaveItems.PATTERN_CURVED_BLADE,
            ForgeweaveItems.PATTERN_KATANA_BLADE,
            ForgeweaveItems.PATTERN_GLAIVE_BLADE,
            // #393: M3.5's bow parts stencil like every other part (upstream registers all of
            // TinkerRegistry's tool parts for stencil crafting the same way).
            ForgeweaveItems.PATTERN_BOW_LIMB,
            ForgeweaveItems.PATTERN_BOW_STRING,
            // #626: the arrow's three parts, stencilled right after the bow pair's upstream.
            ForgeweaveItems.PATTERN_ARROW_HEAD,
            ForgeweaveItems.PATTERN_ARROW_SHAFT,
            ForgeweaveItems.PATTERN_FLETCHING,
            // #677: the armor parts.
            ForgeweaveItems.PATTERN_PLATING_HELMET,
            ForgeweaveItems.PATTERN_PLATING_CHESTPLATE,
            ForgeweaveItems.PATTERN_PLATING_LEGGINGS,
            ForgeweaveItems.PATTERN_PLATING_BOOTS,
            ForgeweaveItems.PATTERN_MAILLE,
            // #271: upstream registers the sharpening kit's pattern for stencil crafting alongside
            // every other part's (TinkerTools#registerItems).
            ForgeweaveItems.PATTERN_SHARPENING_KIT,
            // #605: upstream stencils the shard on the line right after the sharpening kit's
            // (TinkerTools#registerItems:154).
            ForgeweaveItems.PATTERN_SHARD));

    private static List<Supplier<? extends Item>> withRegistered(List<? extends Supplier<? extends Item>> builtIn) {
        List<Supplier<? extends Item>> patterns = new ArrayList<>(builtIn);
        for (PartDefinition part : RegisteredTools.parts()) {
            if (part.pattern() != null) {
                patterns.add(part.pattern());
            }
        }
        return List.copyOf(patterns);
    }

    private final Container container;
    private final ContainerLevelAccess access;
    @Nullable
    private final ResourceHandler<ItemResource> sideInventory;
    private final DataSlot selectedPattern = DataSlot.standalone();
    /**
     * How many of {@link #sideSlots} are actually backed by the neighbor right now (issue #756):
     * {@link #sideSlots} is pre-built up to {@link dev.gkissel.forgeweave.block.SideInventory#maxSlots}'s
     * ceiling so a growing Pattern Chest never runs out of usable slots mid-session (see that
     * method's javadoc), but the panel must still only draw/scroll the neighbor's *current* size, or
     * a nearly-empty chest would show a mostly-empty 256-slot grid. Refreshed every tick in {@link
     * #broadcastChanges}, exactly how {@code ChestMenu#capacity} tracks the chest's own growth.
     */
    private final DataSlot sideInventoryLiveSlots = DataSlot.standalone();
    public final int sideInventorySlotCount;
    /** The side panel's own slots, kept so the client-side panel can lay them out and scroll them (issue #306). */
    public final List<SideInventorySlots.SideSlot> sideSlots;

    /** Client-side: constructed from the open-menu packet ({@code StencilTableBlockEntity#writeMenuData}). */
    public StencilTableMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf buf) {
        this(containerId, playerInventory, new SimpleContainer(CONTAINER_SLOTS), ContainerLevelAccess.NULL, null,
                buf.readVarInt(), StationGroup.STREAM_CODEC.decode(buf));
    }

    /** Server-side: constructed by {@code StencilTableBlockEntity} with the block's real inventory and detected neighbor. */
    public StencilTableMenu(int containerId, Inventory playerInventory, Container container, ContainerLevelAccess access,
            @Nullable ResourceHandler<ItemResource> sideInventory) {
        this(containerId, playerInventory, container, access, sideInventory,
                sideInventory == null ? 0 : sideInventory.size(), groupAt(access));
    }

    /**
     * Server-side, issue #756: like the five-arg constructor, but with an explicit
     * {@code maxSideInventorySlots} ceiling (see {@link dev.gkissel.forgeweave.block.SideInventory#maxSlots})
     * instead of the neighbor's current, possibly-about-to-grow size. {@code
     * StencilTableBlockEntity#createMenu} uses this one; the five-arg constructor stays as-is for
     * every existing GameTest that doesn't care about a growing neighbor.
     */
    public StencilTableMenu(int containerId, Inventory playerInventory, Container container, ContainerLevelAccess access,
            @Nullable ResourceHandler<ItemResource> sideInventory, int maxSideInventorySlots) {
        this(containerId, playerInventory, container, access, sideInventory, maxSideInventorySlots, groupAt(access));
    }

    private StencilTableMenu(int containerId, Inventory playerInventory, Container container, ContainerLevelAccess access,
            @Nullable ResourceHandler<ItemResource> sideInventory, int sideInventorySlotCount, StationGroup stationGroup) {
        super(ForgeweaveMenus.STENCIL_TABLE.get(), containerId, stationGroup);
        checkContainerSize(container, CONTAINER_SLOTS);
        this.container = container;
        this.access = access;
        this.sideInventory = sideInventory;
        this.sideInventorySlotCount = sideInventorySlotCount;
        container.startOpen(playerInventory.player);

        addSlot(new Slot(container, INPUT_SLOT, 48, 35, Slot.Section.INPUT) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return isValidInput(stack);
            }
        });
        addSlot(new OutputSlot(container, OUTPUT_SLOT, 106, 35));

        this.sideSlots = SideInventorySlots.create(sideInventory, sideInventorySlotCount, SIDE_PANEL_X, SIDE_PANEL_Y);
        this.sideSlots.forEach(this::addSlot);

        addDataSlot(selectedPattern);
        selectedPattern.set(-1);
        addDataSlot(sideInventoryLiveSlots);
        sideInventoryLiveSlots.set(sideInventory == null ? 0 : sideInventory.size());

        layoutPlayerInventorySlots(playerInventory);
    }

    /** How many of {@link #sideSlots} are currently real, synced live -- see {@link #sideInventoryLiveSlots}. */
    public int sideInventoryLiveSlots() {
        return sideInventoryLiveSlots.get();
    }

    private void layoutPlayerInventorySlots(Inventory playerInventory) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18, Slot.Section.INVENTORY));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, 142, Slot.Section.HOTBAR));
        }
    }

    /**
     * What the input slot accepts: a blank pattern always, plus an already-stamped one while
     * upstream 1.12's {@code reuseStencils} is on (issue #276, its default). Upstream gates the same
     * thing in two places -- {@code TileStencilTable#isItemValidForSlot} and {@code
     * Pattern#isValidStencil}, both reading {@code Config.reuseStencil} -- which here is this one
     * method, shared by the slot's {@code mayPlace} and {@link #quickMoveStack}'s shift-click path.
     *
     * <p>Reshaping consumes the stamped pattern exactly as a blank one would ({@link OutputSlot#onTake}
     * removes one from the input), so the trade stays 1:1 and no pattern is created or destroyed.
     */
    public static boolean isValidInput(ItemStack stack) {
        if (stack.is(ForgeweaveItems.PATTERN_BLANK.get())) {
            return true;
        }
        return ForgeweaveConfig.read(ForgeweaveConfig.REUSE_STENCILS)
                && PATTERNS.stream().anyMatch(pattern -> stack.is(pattern.get()));
    }

    /** The currently selected pattern index, or {@code -1} for no selection; read by the screen to highlight the pressed button. */
    public int getSelectedPattern() {
        return selectedPattern.get();
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (super.clickMenuButton(player, id)) {
            return true; // a station-group tab (issue #78), handled by StationMenu
        }
        if (id < 0 || id >= PATTERNS.size()) {
            return false;
        }
        selectedPattern.set(id);
        updateResult();
        return true;
    }

    @Override
    public void broadcastChanges() {
        updateResult();
        if (sideInventory != null) {
            sideInventoryLiveSlots.set(sideInventory.size());
        }
        super.broadcastChanges();
    }

    private void updateResult() {
        if (access == ContainerLevelAccess.NULL) {
            return; // client: the server pushes slot contents down instead of computing locally.
        }
        slots.get(OUTPUT_SLOT).set(cut(slots.get(INPUT_SLOT).getItem(), selectedPattern.get()));
    }

    /** What button {@code index} cuts out of {@code input}, or empty if that is nothing. */
    static ItemStack cut(ItemStack input, int index) {
        ItemStack result = input.isEmpty() || index < 0 || index >= PATTERNS.size()
                ? ItemStack.EMPTY
                : new ItemStack(PATTERNS.get(index).get());
        if (!ContentFamilies.itemEnabled(result)) {
            // Content-family toggles ticket: the pattern is for a part only off families take, so
            // it cannot be cut here. The button stays in the grid (its index is what travels as the
            // selection) and simply produces nothing, the same way an empty input slot does.
            result = ItemStack.EMPTY;
        }
        return result;
    }

    private int sideInventoryEnd() {
        return CONTAINER_SLOTS + sideInventorySlotCount;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stackInSlot = slot.getItem();
        ItemStack result = stackInSlot.copy();
        int sideEnd = sideInventoryEnd();
        int playerInvEnd = sideEnd + 36;

        if (index == OUTPUT_SLOT && sideInventorySlotCount > 0) {
            // Upstream ContainerStencilTable#transferStackInSlot: the stamped pattern always
            // shift-clicks into the adjacent Pattern Chest when one is attached, never the player
            // inventory (issue #306).
            if (!moveItemStackTo(stackInSlot, CONTAINER_SLOTS, sideEnd, false)) {
                return ItemStack.EMPTY;
            }
        } else if (index < CONTAINER_SLOTS) { // input, or output with no chest attached -> player inventory
            if (!moveItemStackTo(stackInSlot, sideEnd, playerInvEnd, true)) {
                return ItemStack.EMPTY;
            }
        } else if (index < sideEnd) { // side inventory -> player inventory
            if (!moveItemStackTo(stackInSlot, sideEnd, playerInvEnd, false)) {
                return ItemStack.EMPTY;
            }
        } else if (isValidInput(stackInSlot)) { // player inventory -> input
            if (!moveItemStackTo(stackInSlot, INPUT_SLOT, INPUT_SLOT + 1, false)) {
                return ItemStack.EMPTY;
            }
        } else {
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

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ForgeweaveBlocks.STENCIL_TABLE.get());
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
            slots.get(INPUT_SLOT).remove(1);
            slots.get(INPUT_SLOT).setChanged();
            updateResult();
            super.onTake(player, stack);
        }
    }
}
