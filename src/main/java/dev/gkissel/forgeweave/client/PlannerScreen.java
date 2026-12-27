package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javax.annotation.Nullable;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import net.neoforged.neoforge.network.PacketDistributor;

import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.client.PlannerWidgets.Entries;
import dev.gkissel.forgeweave.client.PlannerWidgets.Grid;
import dev.gkissel.forgeweave.client.PlannerWidgets.Tab;
import dev.gkissel.forgeweave.client.PlannerWidgets.TextBox;
import dev.gkissel.forgeweave.client.PlannerWidgets.TextButton;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.PlateShieldItem;
import dev.gkissel.forgeweave.material.MaterialDisplay;
import dev.gkissel.forgeweave.menu.ContentFamilies;
import dev.gkissel.forgeweave.menu.MakeBlueprintPayload;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.ModifierApplication;
import dev.gkissel.forgeweave.modifier.ModifierCost;
import dev.gkissel.forgeweave.modifier.ModifierPlan;
import dev.gkissel.forgeweave.modifier.PlannedModifier;
import dev.gkissel.forgeweave.planner.Blueprint;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * The tool planner (issue #1240), opened from the Tool Station and Tool Forge. Pick a tool or armor
 * piece, pick a material per part, and read the finished item's stats before spending anything.
 * Client-only: the preview is {@link Blueprint#check}, the station's own assembly and modifier rules
 * run on the client's copy of the registries, so nothing is asked of the server until the player uses
 * the station's one-click assembly with a pinned plan.
 *
 * <p>Laid out like the station it opens from (issue #1257, {@link PlannerLayout}): tool buttons on
 * the left, the build in the middle, stats on the right, in wood or metal to match that station.
 * The middle panel has a tab for the build and one for bookmarks and share codes, plus one for the
 * tool buttons when the window is too narrow to give them a column. The art is the station's own --
 * the tool layers tinted by {@link ToolStationPreview#layerColors}, and the {@link StandPreview}
 * wearing an armor piece.
 */
public class PlannerScreen extends Screen {
    /** What the middle panel shows. {@link #TOOLS} is a tab only in the compact layout. */
    enum View { TOOLS, BUILD, LIBRARY }

    private static final int PREVIEW_SCALE = 4;
    private static final int STAND_SCALE = StandPreview.SCALE - 5;
    /** How much of the caption row the panel's "?" and its mirror image keep clear. */
    private static final int CAPTION_INSET = 11;
    private static final int ERROR_TEXT = 0xFF8B0000;
    private static final int BROKEN_TEXT = 0xFFFF9090;
    private static final int VALUE_TEXT = 0xFFB8B8B8;
    private static final int FADED_TEXT = 0xFF808080;
    private static final int REFUSED_TEXT = 0xFFE05050;
    private static final int FREE_TEXT = 0xFF55FF55;
    private static final int SLOTS_TEXT = 0xFF1E6B1E;
    private static final int WARNING_TEXT = 0xFFFFAA00;

    @Nullable
    private final Screen parent;
    private final InfoPanel.Style style;
    private final List<ToolAssemblyRecipes.Entry> tools;
    @Nullable
    private Blueprint plan;
    /** What the plan comes to, or {@code null} while it cannot be built at all. */
    @Nullable
    private ModifierPlan.Result checked;
    private ItemStack built = ItemStack.EMPTY;
    private View view;
    /** The part whose material the picker is choosing. */
    private int pickingSlot;
    /** Whether the list shows modifiers instead of {@link #pickingSlot}'s materials (issue #1562). */
    private boolean pickingModifiers;
    private PlannerChoices.Sort sort = PlannerChoices.Sort.NAME;
    private List<PlannerChoices.Choice> choices = List.of();
    /** Whether the modifier list is in plain name order instead of planned ones first. */
    private boolean modifiersByName;
    /** What the plan had when the modifier list was last opened or sorted, which stays at its top. */
    private List<ResourceLocation> firstModifiers = List.of();
    private List<PlannerModifiers.Row> allModifiers = List.of();
    private List<PlannerModifiers.Row> modifiers = List.of();
    private List<PlannerBookmarks.Opened> bookmarks = List.of();
    private final PlannerStats stats;
    private Component status = Component.empty();
    /** {@link #status} in a few words, for where the whole of it has no room. */
    private Component shortStatus = Component.empty();
    private boolean statusIsError;
    /** What {@link #blueprintButton}'s tooltip says now, or null before it was first set. */
    @Nullable
    private Optional<Component> shownBlueprintProblem;
    private PlannerLayout layout = PlannerLayout.of(0, 0);
    private final StandPreview stand = new StandPreview();

    // The widgets outlive a resize: init only moves them, so text, scroll and cursor stay as they were.
    final TextBox filter;
    private final TextBox nameBox;
    final TextBox codeBox;
    private final TextButton sortButton;
    private final TextButton pinButton;
    private final TextButton saveButton;
    private final TextButton deleteButton;
    private final TextButton exportButton;
    private final TextButton importButton;
    /** Puts the plan on paper (issue #1559). It needs the station the planner was opened from. */
    final TextButton blueprintButton;
    private final Grid toolGrid;
    private final Grid partGrid;
    final Grid modifiersButton;
    final Grid picker;
    final Grid modifierPicker;
    private final Grid bookmarkList;
    private final Tab toolsTab;
    private final Tab buildTab;
    private final Tab libraryTab;

    /** Opened from a station on {@code start}, or on the pinned plan without one. */
    PlannerScreen(ToolStationScreen station, Optional<Blueprint> start) {
        this(station, station.panelStyle(), start);
    }

    PlannerScreen(@Nullable Screen parent, InfoPanel.Style style) {
        this(parent, style, Optional.empty());
    }

    private PlannerScreen(@Nullable Screen parent, InfoPanel.Style style, Optional<Blueprint> start) {
        super(Component.translatable("gui.forgeweave.planner.title"));
        this.parent = parent;
        this.style = style;
        this.stats = new PlannerStats(style);
        this.tools = ToolAssemblyRecipes.ENTRIES.stream().filter(ContentFamilies::toolEnabled).toList();

        toolGrid = new Grid(style, false, Component.translatable("gui.forgeweave.planner.tools"), new ToolEntries());
        partGrid = new Grid(style, false, Component.translatable("gui.forgeweave.planner.parts"), new PartEntries());
        modifiersButton = new Grid(style, false, Component.translatable("gui.forgeweave.planner.modifiers"),
                new ModifiersButton());
        picker = new Grid(style, true, Component.translatable("gui.forgeweave.planner.materials"), new ChoiceEntries());
        modifierPicker = new Grid(style, true, Component.translatable("gui.forgeweave.planner.modifiers"),
                new ModifierEntries());
        bookmarkList = new Grid(style, true, Component.translatable("gui.forgeweave.planner.library"), new BookmarkEntries());

        filter = textBox("filter", "filter_hint");
        filter.setResponder(text -> refreshChoices());
        nameBox = textBox("bookmark_name", "name_hint");
        nameBox.setMaxLength(PlannerBookmarks.NAME_MAX_LENGTH);
        nameBox.setResponder(text -> refreshButtons());
        codeBox = textBox("code", "code_hint");
        codeBox.setMaxLength(Blueprint.MAX_CODE_LENGTH);

        sortButton = new TextButton(style, sort.label(), this::cycleSort);
        pinButton = new TextButton(style, Component.empty(), this::togglePin);
        saveButton = button("save", this::save);
        deleteButton = button("delete", this::delete);
        exportButton = button("export", this::export);
        importButton = button("import", this::importCode);
        blueprintButton = button("make_blueprint", this::makeBlueprint).withIcon(new ItemStack(Items.PAPER));

        toolsTab = new Tab(Component.translatable("gui.forgeweave.planner.tools"),
                graphics -> ToolStationScreen.renderToolLayers(graphics, ToolAssemblyRecipes.ENTRIES.get(0), 0, 0),
                () -> view == View.TOOLS, () -> show(View.TOOLS));
        ItemStack station = new ItemStack(style == InfoPanel.Style.METAL
                ? ForgeweaveBlocks.TOOL_FORGE.get() : ForgeweaveBlocks.TOOL_STATION.get());
        buildTab = new Tab(Component.translatable("gui.forgeweave.planner.build"),
                graphics -> graphics.renderItem(station, 0, 0), () -> view == View.BUILD, () -> show(View.BUILD));
        ItemStack book = new ItemStack(Items.WRITABLE_BOOK);
        libraryTab = new Tab(Component.translatable("gui.forgeweave.planner.library"),
                graphics -> graphics.renderItem(book, 0, 0), () -> view == View.LIBRARY, () -> show(View.LIBRARY));

        if (start.isPresent()) {
            open(start.get());
        } else {
            PlannerBookmarks.pinned().ifPresent(this::load);
        }
        // Without a plan the first thing to do is pick a tool, unless there is a broken pin to explain.
        view = plan == null && !statusIsError ? View.TOOLS : View.BUILD;
    }

    private static TextBox textBox(String label, String hint) {
        return new TextBox(Minecraft.getInstance().font, Component.translatable("gui.forgeweave.planner." + label),
                Component.translatable("gui.forgeweave.planner." + hint));
    }

    private TextButton button(String key, Runnable action) {
        return new TextButton(style, Component.translatable("gui.forgeweave.planner." + key), action);
    }

    @Override
    protected void init() {
        layout = PlannerLayout.of(width, height);
        if (!layout.compact() && view == View.TOOLS) {
            view = View.BUILD;
        }
        int tab = 0;
        if (layout.compact()) {
            toolsTab.place(layout.tab(tab++), 0);
            addRenderableWidget(toolsTab);
        }
        buildTab.place(layout.tab(tab), tab++);
        addRenderableWidget(buildTab);
        libraryTab.place(layout.tab(tab), tab);
        addRenderableWidget(libraryTab);

        // In the order Tab walks them, which is the order of the steps.
        toolGrid.place(layout.tools(), new PlannerLayout.Cells(
                layout.tools(), PlannerLayout.TOOL_CELL, PlannerLayout.TOOL_CELL, tools.size()));
        addRenderableWidget(toolGrid);
        addRenderableWidget(partGrid); // placed by refresh: its cells depend on the tool
        modifiersButton.place(layout.modifiers(), new PlannerLayout.Cells(
                layout.modifiers(), layout.modifiers().width(), layout.modifiers().height(), 1));
        addRenderableWidget(modifiersButton);
        filter.place(layout.filter());
        addRenderableWidget(filter);
        sortButton.place(layout.sort());
        addRenderableWidget(sortButton);
        picker.placeList(layout.picker());
        addRenderableWidget(picker);
        modifierPicker.placeList(layout.picker());
        addRenderableWidget(modifierPicker);
        blueprintButton.place(layout.blueprint());
        addRenderableWidget(blueprintButton);
        nameBox.place(layout.name());
        addRenderableWidget(nameBox);
        saveButton.place(layout.save());
        addRenderableWidget(saveButton);
        deleteButton.place(layout.delete());
        addRenderableWidget(deleteButton);
        bookmarkList.placeList(layout.bookmarks());
        addRenderableWidget(bookmarkList);
        codeBox.place(layout.code());
        addRenderableWidget(codeBox);
        exportButton.place(layout.export());
        addRenderableWidget(exportButton);
        importButton.place(layout.importCode());
        addRenderableWidget(importButton);
        pinButton.place(layout.pin());
        addRenderableWidget(pinButton);

        ScreenRectangle preview = layout.preview();
        stand.open(minecraft == null ? null : minecraft.level, preview.left() + preview.width() / 2,
                preview.bottom() - 8, STAND_SCALE);
        refreshBookmarks();
        refresh();
    }

    /** A resize rebuilds the widget list, which drops the focus; whoever was typing keeps typing. */
    @Override
    public void resize(Minecraft minecraft, int width, int height) {
        GuiEventListener focused = getFocused();
        super.resize(minecraft, width, height);
        if (focused != null && children().contains(focused)) {
            setFocused(focused);
        }
    }

    @Override
    public void removed() {
        stand.close();
        super.removed();
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Nullable
    private HolderLookup.Provider registries() {
        // Minecraft#getInstance rather than the field: the constructor loads the pinned plan before init.
        Minecraft client = Minecraft.getInstance();
        return client.level == null ? null : client.level.registryAccess();
    }

    void show(View next) {
        if (view != next) {
            status(Component.empty(), false);
        }
        view = next;
        refresh();
    }

    private void status(Component message, boolean error) {
        status(message, error ? ModifierPlanText.titleReason(message, 1) : message, error);
    }

    private void status(Component message, Component shorter, boolean error) {
        status = message;
        shortStatus = shorter;
        statusIsError = error;
    }

    // ------------------------------------------------------------------ plan state

    void select(ToolAssemblyRecipes.Entry entry) {
        HolderLookup.Provider registries = registries();
        if (registries == null) {
            return;
        }
        List<ResourceLocation> materials = new ArrayList<>(entry.slotCount());
        for (int i = 0; i < entry.slotCount(); i++) {
            // Keep the part's material from the last plan where it still fits, so switching from a
            // pickaxe to a shovel keeps the iron head.
            ResourceLocation kept = plan != null && i < plan.materials().size() ? plan.materials().get(i) : null;
            if (kept != null && Blueprint.fitsSlot(registries, entry, i, kept)) {
                materials.add(kept);
                continue;
            }
            List<ResourceLocation> options = Blueprint.materialsFor(registries, entry, i);
            if (options.isEmpty()) {
                show(view == View.TOOLS ? View.BUILD : view);
                status(Component.translatable("gui.forgeweave.planner.error.no_materials"), true);
                return;
            }
            materials.add(options.get(0));
        }
        Blueprint next = new Blueprint(BuiltInRegistries.ITEM.getKey(entry.tool().get()), materials);
        List<PlannedModifier> kept = plan == null ? List.of() : fitting(registries, next, plan.modifiers());
        List<PlannedModifier> before = plan == null ? List.of() : plan.modifiers();
        plan = next.withModifiers(kept);
        sayRemoved(before.stream().filter(modifier -> !kept.contains(modifier)).map(PlannedModifier::id).toList());
        stats.scrollToTop();
        if (view == View.TOOLS) {
            view = View.BUILD;
        }
        pick(0);
    }

    /** Says which modifiers the last change took off the plan, or clears the status when it took none. */
    private void sayRemoved(List<ResourceLocation> removed) {
        MutableComponent names = Component.empty();
        removed.forEach(id -> names.append(names.getSiblings().isEmpty() ? "" : ", ").append(ModifierApplication.name(id)));
        status(removed.isEmpty() ? Component.empty()
                : Component.translatable("gui.forgeweave.planner.removed_modifiers", names),
                Component.translatable("gui.forgeweave.planner.removed_modifiers", removed.size()), false);
    }

    /** The ones of {@code modifiers} that {@code next}'s tool can have. One this world has never heard of stays. */
    private static List<PlannedModifier> fitting(HolderLookup.Provider registries, Blueprint next,
            List<PlannedModifier> modifiers) {
        ItemStack bare = next.preview(registries).orElse(ItemStack.EMPTY);
        if (bare.isEmpty()) {
            return modifiers;
        }
        List<ResourceLocation> fitting = ModifierPlan.fitting(registries, bare);
        return modifiers.stream().filter(modifier -> fitting.contains(modifier.id())
                || ModifierCost.maxLevel(registries, modifier.id()) == 0).toList();
    }

    /** Swaps the material list for the modifier list. */
    void pickModifiers() {
        pickingModifiers = true;
        plannedModifiersFirst();
        refresh();
        modifierPicker.reveal(0);
    }

    private void plannedModifiersFirst() {
        firstModifiers = plan == null ? List.of() : plan.modifiers().stream().map(PlannedModifier::id).toList();
    }

    /** Plans {@code row}'s modifier at {@code level}, or says why that cannot be. */
    private void setLevel(PlannerModifiers.Row row, int level) {
        if (level > row.level() && row.refusal().isPresent()) {
            status(row.refusal().get(), ModifierPlanText.titleReason(row.refusal().get(), row.slots()), true);
            return;
        }
        List<PlannedModifier> before = plan.modifiers();
        plan = plan.withModifier(row.id(), level);
        sayRemoved(before.stream().map(PlannedModifier::id)
                .filter(id -> !id.equals(row.id()) && plan.modifierLevel(id) == 0).toList());
        refresh();
    }

    /** Opens the picker on part {@code slot}, scrolled to the material it has now. */
    void pick(int slot) {
        pickingSlot = slot;
        pickingModifiers = false;
        partGrid.reveal(slot);
        refresh();
        for (int i = 0; plan != null && i < choices.size(); i++) {
            if (choices.get(i).id().equals(plan.materials().get(slot))) {
                picker.reveal(i);
            }
        }
    }

    void load(String code) {
        try {
            open(Blueprint.open(code, Blueprint.ids(registries())));
        } catch (Blueprint.InvalidCode e) {
            status(e.reason(), true);
        }
    }

    /** Shows {@code next}. With a material this world lacks, the rest still opens and the title says which. */
    private void open(Blueprint next) {
        plan = next;
        plannedModifiersFirst();
        pickingSlot = 0;
        stats.scrollToTop();
        Optional<Component> problem = next.unknownMaterial(Blueprint.ids(registries()))
                .map(Blueprint::unknownMaterialMessage);
        status(problem.orElse(Component.empty()), problem.isPresent());
    }

    private Optional<ToolAssemblyRecipes.Entry> entry() {
        return plan == null ? Optional.empty() : plan.entry();
    }

    /** Rebuilds everything that follows from the plan: the built stack, the stat text, the picker. */
    private void refresh() {
        HolderLookup.Provider registries = registries();
        ItemStack bare = plan == null || registries == null ? ItemStack.EMPTY
                : plan.preview(registries).orElse(ItemStack.EMPTY);
        checked = bare.isEmpty() ? null : ModifierPlan.check(registries, bare, plan.modifiers());
        built = checked == null ? ItemStack.EMPTY : checked.built();
        boolean switchedOff = !ForgeweaveConfig.enabled(ForgeweaveConfig.MODIFIERS);
        allModifiers = checked == null || !pickingModifiers || switchedOff && plan.modifiers().isEmpty() ? List.of()
                : PlannerModifiers.rows(registries, plan, bare, checked, firstModifiers);
        stand.setItem(isArmor() ? built : ItemStack.EMPTY);
        stats.show(registries, checked, entry().filter(ToolAssemblyRecipes::isLargeTool).isPresent(), layout.info());
        if (!sorts().contains(sort)) {
            sort = PlannerChoices.Sort.NAME; // a tool's speed means nothing to a helmet
        }
        Component order = !pickingModifiers ? sort.label() : modifiersByName ? PlannerChoices.Sort.NAME.label()
                : Component.translatable("gui.forgeweave.planner.sort.planned");
        sortButton.label(order, Component.translatable("gui.forgeweave.planner.sort", order));
        filter.setTooltip(Tooltip.create(Component.translatable(pickingModifiers
                ? "gui.forgeweave.planner.filter_modifiers" : "gui.forgeweave.planner.filter")));
        partGrid.place(layout.parts(), layout.partCells(entry().map(ToolAssemblyRecipes.Entry::slotCount).orElse(0)));

        toolGrid.visible = !layout.compact() || view == View.TOOLS;
        boolean building = view == View.BUILD && plan != null;
        partGrid.visible = building;
        filter.visible = building;
        sortButton.visible = building;
        modifiersButton.visible = building;
        picker.visible = building && !pickingModifiers;
        modifierPicker.visible = building && pickingModifiers;
        blueprintButton.visible = building;
        boolean library = view == View.LIBRARY;
        nameBox.visible = library;
        saveButton.visible = library;
        deleteButton.visible = library;
        bookmarkList.visible = library;
        codeBox.visible = library;
        exportButton.visible = library;
        importButton.visible = library;
        if (getFocused() instanceof AbstractWidget widget && !widget.visible) {
            setFocused(null);
        }
        refreshButtons();
        refreshChoices();
    }

    private boolean isArmor() {
        return built.get(ForgeweaveDataComponents.ARMOR_STATS.get()) != null;
    }

    private void refreshButtons() {
        boolean pinned = isPinned();
        pinButton.label(Component.translatable(pinned ? "gui.forgeweave.planner.unpin" : "gui.forgeweave.planner.pin"),
                Component.translatable(pinned ? "gui.forgeweave.planner.unpin_hint" : "gui.forgeweave.planner.pin_hint"));
        pinButton.active = plan != null || pinned;
        saveButton.active = plan != null;
        exportButton.active = plan != null;
        deleteButton.active = named().isPresent();
        refreshBlueprintButton();
    }

    /** The paper in the inventory can come and go while the planner is open. */
    @Override
    public void tick() {
        super.tick();
        refreshBlueprintButton();
    }

    private void refreshBlueprintButton() {
        Optional<Component> problem = blueprintProblem();
        if (blueprintButton.active == problem.isEmpty() && problem.equals(shownBlueprintProblem)) {
            return; // a new tooltip every tick would keep restarting its delay
        }
        shownBlueprintProblem = problem;
        blueprintButton.active = problem.isEmpty();
        blueprintButton.label(Component.translatable("gui.forgeweave.planner.make_blueprint"),
                problem.orElseGet(() -> Component.translatable("gui.forgeweave.planner.make_blueprint_hint")));
    }

    /** Why the plan cannot go on paper now. The server decides for itself, see {@link MakeBlueprintPayload#make}. */
    private Optional<Component> blueprintProblem() {
        Minecraft client = Minecraft.getInstance();
        if (!(parent instanceof ToolStationScreen) || client.player == null) {
            return Optional.of(Component.translatable("gui.forgeweave.planner.blueprint_needs_station"));
        }
        if (checked == null || !checked.possible()) {
            return Optional.of(Component.translatable("gui.forgeweave.planner.blueprint_not_possible"));
        }
        if (!client.player.hasInfiniteMaterials() && MakeBlueprintPayload.paper(client.player).isEmpty()) {
            return Optional.of(Component.translatable("gui.forgeweave.planner.blueprint_needs_paper"));
        }
        return Optional.empty();
    }

    void makeBlueprint() {
        if (parent instanceof ToolStationScreen station && blueprintProblem().isEmpty()) {
            PacketDistributor.sendToServer(new MakeBlueprintPayload(station.getMenu().containerId, plan.encode()));
            status(Component.translatable("gui.forgeweave.planner.blueprint_made"), false);
        }
    }

    /** Whether the pin button unpins: the plan is the pinned one, or there is only a pin that failed to load. */
    private boolean isPinned() {
        Optional<String> pinned = PlannerBookmarks.pinned();
        return plan == null ? pinned.isPresent() : pinned.filter(plan.encode()::equals).isPresent();
    }

    /** Where the tool buttons are, for a player who has not picked one. */
    private MutableComponent pickToolHint() {
        return Component.translatable(layout.compact()
                ? "gui.forgeweave.planner.pick_tool_tab" : "gui.forgeweave.planner.pick_tool");
    }

    private void refreshChoices() {
        modifiers = PlannerModifiers.list(allModifiers, filter.getValue(), modifiersByName);
        modifierPicker.update();
        choices = pickingModifiers || entry().isEmpty() || registries() == null ? List.of() : PlannerChoices.list(
                registries(), entry().orElseThrow(), plan, pickingSlot, sort, filter.getValue());
        picker.update();
    }

    /** What the picker can sort by. #1261: a shield neither digs nor hits, so it has no such columns. */
    private List<PlannerChoices.Sort> sorts() {
        return built.getItem() instanceof PlateShieldItem
                ? List.of(PlannerChoices.Sort.NAME, PlannerChoices.Sort.DURABILITY)
                : PlannerChoices.Sort.forTool(isArmor());
    }

    void cycleSort() {
        if (pickingModifiers) {
            modifiersByName = !modifiersByName;
            plannedModifiersFirst();
            refresh();
            return;
        }
        List<PlannerChoices.Sort> sorts = sorts();
        sort = sorts.get((sorts.indexOf(sort) + 1) % sorts.size());
        refresh();
    }

    // ------------------------------------------------------------------ bookmarks and codes

    void refreshBookmarks() {
        bookmarks = PlannerBookmarks.opened(Blueprint.ids(registries()));
        bookmarkList.update();
    }

    /** The bookmark called what the name box says. */
    private Optional<PlannerBookmarks.Bookmark> named() {
        String name = nameBox.getValue().strip();
        return PlannerBookmarks.all().stream().filter(bookmark -> bookmark.name().equals(name)).findFirst();
    }

    private void save() {
        if (plan == null) {
            return;
        }
        String name = nameBox.getValue().strip();
        if (name.isEmpty()) {
            name = built.getHoverName().getString();
        }
        name = PlannerBookmarks.add(name, plan.encode());
        status(Component.translatable("gui.forgeweave.planner.saved", name), false);
        refreshBookmarks();
        bookmarkList.reveal(bookmarks.size() - 1);
        refreshButtons();
    }

    private void delete() {
        named().ifPresent(bookmark -> {
            PlannerBookmarks.remove(bookmark);
            status(Component.translatable("gui.forgeweave.planner.deleted", bookmark.name()), false);
            refreshBookmarks();
            refreshButtons();
        });
    }

    private void togglePin() {
        boolean pinned = isPinned();
        if (!pinned && plan == null) {
            return;
        }
        PlannerBookmarks.pin(pinned ? null : plan.encode());
        status(Component.translatable(pinned ? "gui.forgeweave.planner.unpinned" : "gui.forgeweave.planner.pinned"), false);
        refresh();
    }

    private void export() {
        if (plan == null || minecraft == null) {
            return;
        }
        String code = plan.encode();
        codeBox.setValue(code);
        minecraft.keyboardHandler.setClipboard(code);
        status(Component.translatable("gui.forgeweave.planner.exported"), false);
    }

    void importCode() {
        String code = codeBox.getValue().isBlank() && minecraft != null
                ? minecraft.keyboardHandler.getClipboard() : codeBox.getValue();
        load(code);
        if (!statusIsError) {
            status(Component.translatable("gui.forgeweave.planner.imported"), false);
        }
        refresh();
    }

    // ------------------------------------------------------------------ rendering

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        ScreenRectangle panel = layout.panel();
        PlannerWidgets.panel(graphics, panel);
        if (!layout.compact()) {
            ToolStationScreen.beam(graphics, style, layout.tools().left() - PlannerLayout.BEAM_END, panel.top(),
                    layout.tools().width());
        }
        ScreenRectangle info = layout.info();
        ToolStationScreen.beam(graphics, style, info.left() - PlannerLayout.BEAM_END, panel.top(), info.width());
        stats.render(graphics);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTitle(graphics, mouseX, mouseY);
        if (view == View.BUILD) {
            renderBuild(graphics);
        } else if (view == View.LIBRARY) {
            renderLibrary(graphics, mouseX, mouseY);
        }
        stats.renderHover(graphics, mouseX, mouseY);
    }

    /** The screen's title, or on the build tab whatever the last action had to say. */
    private void renderTitle(GuiGraphics graphics, int mouseX, int mouseY) {
        boolean saying = view != View.LIBRARY && plan != null && !status.getString().isEmpty();
        ScreenRectangle area = layout.title();
        Component whole = saying ? status : title;
        Component text = saying && font.width(status) > area.width() ? shortStatus : whole;
        graphics.drawString(font, PlannerWidgets.fit(font, text, area.width()), area.left(), area.top() + 4,
                saying && statusIsError ? ERROR_TEXT : PlannerWidgets.PANEL_TEXT, false);
        if (font.width(whole) > area.width() && area.containsPoint(mouseX, mouseY)) {
            setTooltipForNextRenderPass(whole);
        }
    }

    private void renderBuild(GuiGraphics graphics) {
        Optional<ToolAssemblyRecipes.Entry> entry = entry();
        if (entry.isEmpty() || plan == null) {
            int x = layout.preview().left();
            int y = layout.preview().top();
            int room = layout.picker().width();
            if (statusIsError) {
                graphics.drawWordWrap(font, status, x, y, room, ERROR_TEXT);
                y += font.wordWrapHeight(status, room) + font.lineHeight;
            }
            graphics.drawWordWrap(font, pickToolHint(), x, y, room, PlannerWidgets.PANEL_TEXT);
            return;
        }
        ScreenRectangle box = layout.preview();
        PlannerWidgets.slot(graphics, box.left(), box.top(), box.width(), box.height());
        if (pickingModifiers && allModifiers.isEmpty() && !ForgeweaveConfig.enabled(ForgeweaveConfig.MODIFIERS)) {
            graphics.drawWordWrap(font, Component.translatable("gui.forgeweave.modifier.modifiers_disabled"),
                    layout.picker().left() + 6, layout.picker().top() + 6, layout.picker().width() - 12, WARNING_TEXT);
        } else if (pickingModifiers ? modifiers.isEmpty() : choices.isEmpty()) {
            renderEmptyList(graphics, layout.picker(), pickingModifiers
                    ? "gui.forgeweave.planner.no_modifier_matches" : "gui.forgeweave.planner.no_matches");
        }
        if (entry.get().constants().category() == ToolConstants.Category.ARMOR) {
            stand.render(graphics);
            PlannerWidgets.restoreBlending();
            return;
        }
        int size = 16 * PREVIEW_SCALE;
        graphics.pose().pushPose();
        graphics.pose().translate(box.left() + (box.width() - size) / 2.0F, box.top() + (box.height() - size) / 2.0F, 0.0F);
        graphics.pose().scale(PREVIEW_SCALE, PREVIEW_SCALE, 1.0F);
        if (built.isEmpty()) {
            renderPlan(graphics, entry.get(), plan);
        } else {
            // The item itself, so its modifiers' marks are the ones the finished tool will have.
            graphics.renderItem(built, 0, 0);
            PlannerWidgets.restoreBlending();
        }
        graphics.pose().popPose();
    }

    /** {@code blueprint}'s tool in its materials' colours, in a 16x16 box at the origin. */
    private static void renderPlan(GuiGraphics graphics, ToolAssemblyRecipes.Entry entry, Blueprint blueprint) {
        ToolStationScreen.renderToolLayers(graphics, entry, 0, 0, ToolStationPreview.layerColors(entry,
                slot -> Blueprint.part(entry, slot, blueprint.materials().get(slot)), ForgeweaveItemColors::materialColor));
    }

    private void renderLibrary(GuiGraphics graphics, int mouseX, int mouseY) {
        if (bookmarks.isEmpty()) {
            renderEmptyList(graphics, layout.bookmarks(), "gui.forgeweave.planner.no_bookmarks");
        }
        ScreenRectangle area = layout.status();
        int shown = area.height() / font.lineHeight;
        boolean fits = font.wordWrapHeight(status, area.width()) <= shown * font.lineHeight;
        List<FormattedCharSequence> lines = font.split(fits ? status : shortStatus, area.width());
        for (int i = 0; i < Math.min(shown, lines.size()); i++) {
            graphics.drawString(font, lines.get(i), area.left(), area.top() + i * font.lineHeight,
                    statusIsError ? ERROR_TEXT : PlannerWidgets.PANEL_TEXT, false);
        }
        if (!fits && area.containsPoint(mouseX, mouseY)) {
            setTooltipForNextRenderPass(status);
        }
    }

    private void renderEmptyList(GuiGraphics graphics, ScreenRectangle list, String key) {
        graphics.drawWordWrap(font, Component.translatable(key), list.left() + 6, list.top() + 6, list.width() - 12,
                PlannerWidgets.HINT_TEXT);
    }

    // ------------------------------------------------------------------ the grids' contents

    /** Step one: a station side button per tool, pressed in for the planned one. */
    private final class ToolEntries implements Entries {
        @Override
        public int count() {
            return tools.size();
        }

        @Override
        public void render(GuiGraphics graphics, int index, ScreenRectangle cell, boolean hovered) {
            ToolAssemblyRecipes.Entry tool = tools.get(index);
            boolean selected = entry().filter(tool::equals).isPresent();
            PlannerWidgets.button(graphics, style, cell.left() + 1, cell.top() + 1, 18, 18, selected || hovered);
            ToolStationScreen.renderToolLayers(graphics, tool, cell.left() + 2, cell.top() + 2);
            if (selected) {
                // The station's pressed-in sprite is hard to tell from the idle one, so the choice gets a border.
                graphics.renderOutline(cell.left(), cell.top(), cell.width(), cell.height(), PlannerWidgets.DARK_TEXT);
            }
        }

        @Override
        public List<Component> describe(int index) {
            return List.of(new ItemStack(tools.get(index).tool().get()).getHoverName());
        }

        @Override
        public void pick(int index) {
            select(tools.get(index));
        }
    }

    /** Step two: a button per part, with the part in its slot and its material beside it. */
    private final class PartEntries implements Entries {
        @Override
        public int count() {
            return entry().map(ToolAssemblyRecipes.Entry::slotCount).orElse(0);
        }

        private ItemStack part(int index) {
            return Blueprint.part(entry().orElseThrow(), index, plan.materials().get(index));
        }

        @Override
        public void render(GuiGraphics graphics, int index, ScreenRectangle cell, boolean hovered) {
            boolean selected = !pickingModifiers && index == pickingSlot;
            ResourceLocation material = plan.materials().get(index);
            boolean known = Blueprint.fitsSlot(registries(), entry().orElseThrow(), index, material);
            FormattedText name = FormattedText.of(
                    known ? MaterialDisplay.name(registries(), material).getString() : material.toString());
            int color = known ? PlannerWidgets.DARK_TEXT : ERROR_TEXT;
            PlannerWidgets.button(graphics, style, cell.left(), cell.top(), cell.width(), cell.height(),
                    selected || hovered);
            if (cell.height() > PlannerLayout.PART_H) {
                // Two to a row: too narrow for a name beside the part, tall enough for one under it.
                graphics.renderItem(part(index), cell.left() + (cell.width() - 16) / 2, cell.top() + 1);
                PlannerWidgets.restoreBlending();
                FormattedCharSequence label = PlannerWidgets.fit(font, name, cell.width() - 4);
                graphics.drawString(font, label, cell.left() + (cell.width() - font.width(label)) / 2,
                        cell.bottom() - 9, color, false);
            } else {
                PlannerWidgets.slot(graphics, cell.left(), cell.top(), 18, 18);
                graphics.renderItem(part(index), cell.left() + 1, cell.top() + 1);
                PlannerWidgets.restoreBlending();
                int room = cell.width() - 18 - 5;
                if (room >= font.width("...")) {
                    graphics.drawString(font, PlannerWidgets.fit(font, name, room), cell.left() + 20, cell.top() + 5,
                            color, false);
                }
            }
            if (selected) {
                graphics.renderOutline(cell.left(), cell.top(), cell.width(), cell.height(), PlannerWidgets.DARK_TEXT);
            }
        }

        @Override
        public List<Component> describe(int index) {
            ToolAssemblyRecipes.Entry entry = entry().orElseThrow();
            ResourceLocation material = plan.materials().get(index);
            if (!Blueprint.fitsSlot(registries(), entry, index, material)) {
                return List.of(Blueprint.unknownMaterialMessage(material).copy().withStyle(ChatFormatting.RED));
            }
            ToolConstants.Entry tool = entry.constants();
            return tool.category() == ToolConstants.Category.ARMOR
                    ? List.of(part(index).getHoverName(), StationText.armorPartRole(tool.parts().get(index).role()))
                    : List.of(part(index).getHoverName());
        }

        @Override
        public void pick(int index) {
            PlannerScreen.this.pick(index);
        }
    }

    /** Step three: one button under the parts, with the slots the plan has left (issue #1562). */
    private final class ModifiersButton implements Entries {
        private final ItemStack icon = new ItemStack(ForgeweaveBlocks.MODIFIER_WORKTABLE.get());

        @Override
        public int count() {
            return 1;
        }

        @Override
        public void render(GuiGraphics graphics, int index, ScreenRectangle cell, boolean hovered) {
            PlannerWidgets.button(graphics, style, cell.left(), cell.top(), cell.width(), cell.height(),
                    pickingModifiers || hovered);
            graphics.renderItem(icon, cell.left() + 1, cell.top() + 1);
            PlannerWidgets.restoreBlending();
            String left = checked == null ? "" : Integer.toString(ForgeweaveModifiers.freeSlots(built));
            int leftX = cell.right() - 5 - font.width(left);
            graphics.drawString(font, PlannerWidgets.fit(font, modifiersButton.getMessage(), leftX - cell.left() - 22),
                    cell.left() + 20, cell.top() + 5, PlannerWidgets.DARK_TEXT, false);
            graphics.drawString(font, left, leftX, cell.top() + 5,
                    checked != null && checked.possible() ? SLOTS_TEXT : ERROR_TEXT, false);
            if (pickingModifiers) {
                graphics.renderOutline(cell.left(), cell.top(), cell.width(), cell.height(), PlannerWidgets.DARK_TEXT);
            }
        }

        @Override
        public List<Component> describe(int index) {
            return checked == null ? List.of(modifiersButton.getMessage()) : List.of(modifiersButton.getMessage(),
                    Component.translatable("gui.forgeweave.tool_station.modifier_slots",
                            ForgeweaveModifiers.freeSlots(built)).withStyle(ChatFormatting.GRAY));
        }

        @Override
        public void pick(int index) {
            pickModifiers();
        }
    }

    /** The modifiers that fit the piece. A click adds a level, and a planned row has buttons for both ways. */
    final class ModifierEntries implements Entries {
        private static final int STEP = 9;

        @Override
        public int count() {
            return modifiers.size();
        }

        private static ScreenRectangle plus(ScreenRectangle cell) {
            return new ScreenRectangle(cell.right() - 1 - STEP, cell.top() + 1, STEP, STEP);
        }

        private ScreenRectangle minus(ScreenRectangle cell, PlannerModifiers.Row row) {
            return new ScreenRectangle(plus(cell).left() - font.width(levels(row)) - 4 - STEP, cell.top() + 1, STEP, STEP);
        }

        private static String levels(PlannerModifiers.Row row) {
            return row.level() + "/" + row.max();
        }

        @Override
        public void render(GuiGraphics graphics, int index, ScreenRectangle cell, boolean hovered) {
            PlannerModifiers.Row row = modifiers.get(index);
            PlannerWidgets.row(graphics, cell, row.planned(), hovered);
            graphics.pose().pushPose();
            graphics.pose().translate(cell.left() + 1, cell.top() + 1, 0.0F);
            graphics.pose().scale(0.5F, 0.5F, 1.0F);
            graphics.renderItem(row.icon(), 0, 0);
            graphics.pose().popPose();
            PlannerWidgets.restoreBlending();
            boolean fits = row.planned() ? row.problem().isEmpty() : row.refusal().isEmpty();
            int end;
            if (row.planned()) {
                ScreenRectangle minus = minus(cell, row);
                ScreenRectangle plus = plus(cell);
                double mouseX = minecraft.mouseHandler.xpos() * width / minecraft.getWindow().getScreenWidth();
                PlannerWidgets.stepButton(graphics, minus, false, true, hovered && on(minus, mouseX));
                PlannerWidgets.stepButton(graphics, plus, true, row.refusal().isEmpty(), hovered && on(plus, mouseX));
                graphics.drawString(font, levels(row), minus.right() + 2, cell.top() + 2,
                        fits ? PlannerWidgets.LIGHT_TEXT : BROKEN_TEXT, false);
                end = minus.left();
            } else {
                Component text = row.refusal().map(reason -> ModifierPlanText.shortReason(reason, row.slots()))
                        .orElseGet(() -> ModifierPlanText.slots(row.slots()));
                end = cell.right() - 2 - font.width(text);
                graphics.drawString(font, text, end, cell.top() + 2,
                        !fits ? REFUSED_TEXT : row.slots() <= 0 ? FREE_TEXT : VALUE_TEXT, false);
            }
            graphics.drawString(font, PlannerWidgets.fit(font, FormattedText.of(row.name().getString()),
                    end - cell.left() - 15), cell.left() + 12, cell.top() + 2,
                    fits ? PlannerWidgets.LIGHT_TEXT : row.planned() ? BROKEN_TEXT : FADED_TEXT, false);
        }

        private static boolean on(ScreenRectangle button, double mouseX) {
            return mouseX >= button.left() && mouseX < button.right();
        }

        @Override
        public List<Component> describe(int index) {
            return modifiers.get(index).describe();
        }

        @Override
        public void pick(int index) {
            PlannerModifiers.Row row = modifiers.get(index);
            setLevel(row, row.level() + 1);
        }

        @Override
        public void pick(int index, ScreenRectangle cell, double mouseX) {
            PlannerModifiers.Row row = modifiers.get(index);
            boolean less = row.planned() && on(minus(cell, row), mouseX);
            setLevel(row, less ? row.level() - 1 : row.level() + 1);
        }

        @Override
        public boolean key(int index, int keyCode) {
            PlannerModifiers.Row row = modifiers.get(index);
            if (keyCode == InputConstants.KEY_EQUALS || keyCode == InputConstants.KEY_ADD) {
                setLevel(row, row.level() + 1);
                return true;
            }
            if (row.planned() && (keyCode == InputConstants.KEY_MINUS || keyCode == GLFW.GLFW_KEY_KP_SUBTRACT)) {
                setLevel(row, row.level() - 1);
                return true;
            }
            return false;
        }
    }

    /** The materials that can make the selected part. */
    private final class ChoiceEntries implements Entries {
        @Override
        public int count() {
            return choices.size();
        }

        @Override
        public void render(GuiGraphics graphics, int index, ScreenRectangle cell, boolean hovered) {
            PlannerChoices.Choice choice = choices.get(index);
            PlannerWidgets.row(graphics, cell, choice.id().equals(plan.materials().get(pickingSlot)), hovered);
            graphics.pose().pushPose();
            graphics.pose().translate(cell.left() + 1, cell.top() + 1, 0.0F);
            graphics.pose().scale(0.5F, 0.5F, 1.0F);
            graphics.renderItem(Blueprint.part(entry().orElseThrow(), pickingSlot, choice.id()), 0, 0);
            graphics.pose().popPose();
            PlannerWidgets.restoreBlending();
            String value = sort == PlannerChoices.Sort.NAME ? "" : StationText.formatNumber(choice.value());
            int valueW = font.width(value);
            int room = cell.width() - 12 - (valueW == 0 ? 2 : valueW + 6);
            graphics.drawString(font, PlannerWidgets.fit(font, FormattedText.of(choice.name().getString()), room),
                    cell.left() + 12, cell.top() + 2, PlannerWidgets.LIGHT_TEXT, false);
            graphics.drawString(font, value, cell.right() - 2 - valueW, cell.top() + 2, VALUE_TEXT, false);
        }

        @Override
        public List<Component> describe(int index) {
            List<Component> lines = new ArrayList<>();
            lines.add(choices.get(index).name());
            lines.addAll(choices.get(index).traits());
            lines.addAll(choices.get(index).notes());
            return lines;
        }

        @Override
        public void pick(int index) {
            plan = plan.with(pickingSlot, choices.get(index).id());
            status(Component.empty(), false);
            refresh();
        }
    }

    private final class BookmarkEntries implements Entries {
        @Override
        public int count() {
            return bookmarks.size();
        }

        private boolean pinned(PlannerBookmarks.Opened saved) {
            return PlannerBookmarks.pinned().filter(saved.bookmark().code()::equals).isPresent();
        }

        @Override
        public void render(GuiGraphics graphics, int index, ScreenRectangle cell, boolean hovered) {
            PlannerBookmarks.Opened saved = bookmarks.get(index);
            PlannerWidgets.row(graphics, cell, saved.plan() != null && saved.plan().equals(plan), hovered);
            if (saved.plan() != null) {
                graphics.pose().pushPose();
                graphics.pose().translate(cell.left() + 1, cell.top() + 1, 0.0F);
                graphics.pose().scale(0.5F, 0.5F, 1.0F);
                renderPlan(graphics, saved.plan().entry().orElseThrow(), saved.plan());
                graphics.pose().popPose();
            }
            Component mark = pinned(saved) ? Component.translatable("gui.forgeweave.planner.pinned_mark") : Component.empty();
            int markW = font.width(mark);
            graphics.drawString(font, PlannerWidgets.fit(font, FormattedText.of(saved.bookmark().name()),
                    cell.width() - 14 - (markW == 0 ? 0 : markW + 4)), cell.left() + 12, cell.top() + 2,
                    saved.plan() == null ? BROKEN_TEXT : PlannerWidgets.LIGHT_TEXT, false);
            graphics.drawString(font, mark, cell.right() - 2 - markW, cell.top() + 2, VALUE_TEXT, false);
        }

        @Override
        public List<Component> describe(int index) {
            PlannerBookmarks.Opened saved = bookmarks.get(index);
            Component name = Component.literal(saved.bookmark().name());
            return saved.plan() == null ? List.of(name, saved.problem().copy().withStyle(ChatFormatting.RED))
                    : List.of(name, new ItemStack(saved.plan().entry().orElseThrow().tool().get()).getHoverName().copy()
                            .withStyle(ChatFormatting.GRAY));
        }

        @Override
        public void pick(int index) {
            nameBox.setValue(bookmarks.get(index).bookmark().name());
            load(bookmarks.get(index).bookmark().code());
            refresh();
        }
    }

    // ------------------------------------------------------------------ input

    private boolean standShown() {
        return view == View.BUILD && isArmor();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == InputConstants.MOUSE_BUTTON_LEFT && stats.mouseClicked(mouseX, mouseY)) {
            return true;
        }
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        setFocused(null); // a click on nothing ends typing, so the inventory key closes the screen again
        return standShown() && stand.mouseClicked(mouseX, mouseY);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (stats.mouseDragged(mouseY)) {
            return true;
        }
        stand.mouseDragged(mouseX);
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        stats.mouseReleased();
        stand.mouseReleased();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (layout.info().containsPoint((int) mouseX, (int) mouseY)) {
            stats.scroll((int) -Math.signum(scrollY));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    /**
     * Escape always goes back to the station, as in the station's own rename field. The inventory key
     * does too, like any station, unless a text field is taking letters. Page Up and Page Down scroll
     * the stats, which no widget covers.
     */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (super.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        if (getFocused() instanceof EditBox box && box.canConsumeInput()) {
            return false;
        }
        if (keyCode == InputConstants.KEY_PAGEUP || keyCode == InputConstants.KEY_PAGEDOWN) {
            stats.scroll(keyCode == InputConstants.KEY_PAGEUP ? -5 : 5);
            return true;
        }
        if (minecraft != null && minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ for the screenshot harness

    PlannerLayout layout() {
        return layout;
    }

    @Nullable
    Blueprint plan() {
        return plan;
    }
}
