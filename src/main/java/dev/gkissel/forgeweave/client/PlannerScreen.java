package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import javax.annotation.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ToolTooltip;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.MaterialDisplay;
import dev.gkissel.forgeweave.menu.ContentFamilies;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.planner.Blueprint;
import dev.gkissel.forgeweave.tool.ArmorStats;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolMaterials;
import dev.gkissel.forgeweave.tool.ToolStats;

/**
 * The tool planner (issue #1240), opened from the Tool Station and Tool Forge. Pick a tool or armor
 * piece, pick a material per part, and read the finished item's stats before spending anything.
 * Client-only: the preview is {@link Blueprint#preview}, the station's own assembly run on the
 * client's copy of the registries, so nothing is asked of the server until the player uses the
 * station's one-click assembly with a pinned plan.
 *
 * <p>Three columns: the tool grid with the bookmarks under it; the preview, the part rows and the
 * share code; and on the right the stat panel, with the material picker above it while a part row
 * is selected. The art is the station's own -- the tool layers tinted by
 * {@link ToolStationPreview#layerColors}, and the {@link StandPreview} wearing an armor piece.
 */
public class PlannerScreen extends Screen {
    private static final int COLUMN_A = 126;
    private static final int COLUMN_B = 128;
    private static final int GAP = 8;
    private static final int TOTAL_W = COLUMN_A + GAP + COLUMN_B + GAP + InfoPanel.WIDTH;
    private static final int TOTAL_H = 224;
    private static final int CELL = 18;
    private static final int GRID_COLUMNS = 7;
    private static final int ROW = 11;
    private static final int PART_ROW = 18;
    private static final int PICKER_ROWS = 9;
    private static final int BOOKMARK_ROWS = 5;
    private static final int PREVIEW_SIZE = 64;
    private static final int TEXT = 0xFFE0E0E0;
    private static final int HOVER_FILL = 0x40FFFFFF;
    private static final int SELECTED_FILL = 0x80FFFFFF;
    private static final int PANEL_FILL = 0xA0000000;

    /** How the material picker orders its list; each stat sorts best first. */
    enum Sort {
        NAME, DURABILITY, MINING_SPEED, ATTACK, ARMOR, TOUGHNESS;

        Component label() {
            return Component.translatable("gui.forgeweave.planner.sort", Component.translatable(
                    "gui.forgeweave.planner.sort." + name().toLowerCase(Locale.ROOT)));
        }

        static List<Sort> forTool(boolean armor) {
            return armor ? List.of(NAME, DURABILITY, ARMOR, TOUGHNESS) : List.of(NAME, DURABILITY, MINING_SPEED, ATTACK);
        }

        float of(ItemStack built) {
            ArmorStats armor = built.get(ForgeweaveDataComponents.ARMOR_STATS.get());
            ToolStats.Stats tool = armor == null ? ForgeweaveModifiers.effectiveStats(built) : null;
            return switch (this) {
                case NAME -> 0.0F;
                case DURABILITY -> built.getOrDefault(DataComponents.MAX_DAMAGE, 0);
                case MINING_SPEED -> tool == null ? 0.0F : tool.miningSpeed();
                case ATTACK -> tool == null ? 0.0F : tool.attackDamage();
                case ARMOR -> armor == null ? 0.0F : armor.armor();
                case TOUGHNESS -> armor == null ? 0.0F : armor.toughness();
            };
        }
    }

    /** One row of the material picker: the material and what the tool would read with it in this slot. */
    private record Choice(Identifier id, Component name, float value) {}

    @Nullable
    private final Screen parent;
    private final List<ToolAssemblyRecipes.Entry> tools;
    @Nullable
    private Blueprint plan;
    private ItemStack built = ItemStack.EMPTY;
    /** The part row whose material the picker is choosing, or -1 with the picker closed. */
    private int pickingSlot = -1;
    private Sort sort = Sort.NAME;
    private List<Choice> choices = List.of();
    private int pickerScroll;
    private int bookmarkScroll;
    private int statsScroll;
    private Component status = Component.empty();
    private List<Component> statLines = List.of();
    @Nullable
    private EditBox filter;
    @Nullable
    private EditBox nameBox;
    @Nullable
    private EditBox codeBox;
    @Nullable
    private Button sortButton;
    @Nullable
    private Button pinButton;
    private final StandPreview stand = new StandPreview();
    private int left;
    private int top;

    public PlannerScreen(@Nullable Screen parent) {
        super(Component.translatable("gui.forgeweave.planner.title"));
        this.parent = parent;
        this.tools = ToolAssemblyRecipes.ENTRIES.stream().filter(ContentFamilies::toolEnabled).toList();
        PlannerBookmarks.pinned().ifPresent(this::load);
    }

    @Override
    protected void init() {
        left = (width - TOTAL_W) / 2;
        top = Math.max(4, (height - TOTAL_H) / 2);
        int a = left;
        int b = left + COLUMN_A + GAP;
        int c = b + COLUMN_B + GAP;

        int belowGrid = top + 12 + gridRows() * CELL + 4;
        nameBox = addRenderableWidget(new EditBox(font, a, belowGrid, COLUMN_A, 14,
                Component.translatable("gui.forgeweave.planner.bookmark_name")));
        nameBox.setHint(Component.translatable("gui.forgeweave.planner.bookmark_name").withStyle(ChatFormatting.DARK_GRAY));
        nameBox.setMaxLength(32);
        int third = (COLUMN_A - 4) / 3;
        addRenderableWidget(Button.builder(Component.translatable("gui.forgeweave.planner.save"), button -> save())
                .bounds(a, belowGrid + 16, third, 16).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.forgeweave.planner.delete"), button -> delete())
                .bounds(a + third + 2, belowGrid + 16, third, 16).build());
        pinButton = addRenderableWidget(Button.builder(Component.empty(), button -> togglePin())
                .bounds(a + (third + 2) * 2, belowGrid + 16, third, 16).build());

        int codeY = top + 12 + PREVIEW_SIZE + 6 + 4 * PART_ROW + 4;
        codeBox = addRenderableWidget(new EditBox(font, b, codeY, COLUMN_B, 14,
                Component.translatable("gui.forgeweave.planner.code")));
        codeBox.setMaxLength(Blueprint.MAX_CODE_LENGTH);
        codeBox.setHint(Component.translatable("gui.forgeweave.planner.code_hint").withStyle(ChatFormatting.DARK_GRAY));
        int half = (COLUMN_B - 2) / 2;
        addRenderableWidget(Button.builder(Component.translatable("gui.forgeweave.planner.export"), button -> export())
                .bounds(b, codeY + 16, half, 16).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.forgeweave.planner.import"), button -> importCode())
                .bounds(b + half + 2, codeY + 16, half, 16).build());

        filter = addRenderableWidget(new EditBox(font, c, top + 12, InfoPanel.WIDTH, 14,
                Component.translatable("gui.forgeweave.planner.filter")));
        filter.setHint(Component.translatable("gui.forgeweave.planner.filter").withStyle(ChatFormatting.DARK_GRAY));
        filter.setResponder(text -> refreshChoices());
        sortButton = addRenderableWidget(Button.builder(sort.label(), button -> cycleSort())
                .bounds(c, top + 28, InfoPanel.WIDTH, 16).build());

        stand.open(minecraft == null ? null : minecraft.level, b + COLUMN_B / 2, top + 12 + PREVIEW_SIZE + 2,
                StandPreview.SCALE - 5);
        refresh();
    }

    @Override
    public void removed() {
        stand.close();
        super.removed();
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.gui.setScreen(parent);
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

    // ------------------------------------------------------------------ plan state

    private void select(ToolAssemblyRecipes.Entry entry) {
        HolderLookup.Provider registries = registries();
        if (registries == null) {
            return;
        }
        List<Identifier> materials = new ArrayList<>(entry.slotCount());
        for (int i = 0; i < entry.slotCount(); i++) {
            // Keep the part's material from the last plan where it still fits, so switching from a
            // pickaxe to a shovel keeps the iron head.
            Identifier kept = plan != null && i < plan.materials().size() ? plan.materials().get(i) : null;
            if (kept != null && Blueprint.fitsSlot(registries, entry, i, kept)) {
                materials.add(kept);
                continue;
            }
            List<Identifier> options = Blueprint.materialsFor(registries, entry, i);
            if (options.isEmpty()) {
                status = Component.translatable("gui.forgeweave.planner.error.no_materials");
                return;
            }
            materials.add(options.get(0));
        }
        plan = new Blueprint(BuiltInRegistries.ITEM.getKey(entry.tool().get()), materials);
        pickingSlot = -1;
        status = Component.empty();
        refresh();
    }

    private void load(String code) {
        try {
            plan = Blueprint.decode(code, Blueprint.ids(registries()));
            status = Component.empty();
        } catch (Blueprint.InvalidCode e) {
            status = e.reason().copy().withStyle(ChatFormatting.RED);
        }
        pickingSlot = -1;
    }

    private Optional<ToolAssemblyRecipes.Entry> entry() {
        return plan == null ? Optional.empty() : plan.entry();
    }

    /** Rebuilds everything that follows from the plan: the built stack, the stat text, the picker. */
    private void refresh() {
        HolderLookup.Provider registries = registries();
        built = plan == null || registries == null ? ItemStack.EMPTY : plan.preview(registries).orElse(ItemStack.EMPTY);
        stand.setItem(built.get(ForgeweaveDataComponents.ARMOR_STATS.get()) != null ? built : ItemStack.EMPTY);
        statLines = statLines(registries);
        statsScroll = 0;
        if (pinButton != null) {
            boolean pinned = plan != null && PlannerBookmarks.pinned().filter(plan.encode()::equals).isPresent();
            pinButton.setMessage(Component.translatable(pinned ? "gui.forgeweave.planner.unpin" : "gui.forgeweave.planner.pin"));
            pinButton.active = plan != null;
        }
        boolean picking = pickingSlot >= 0;
        if (filter != null && sortButton != null) {
            filter.visible = picking;
            sortButton.visible = picking;
        }
        refreshChoices();
    }

    /** The station's own info-panel text for the built item, plus the planner's two extra lines. */
    private List<Component> statLines(@Nullable HolderLookup.Provider registries) {
        if (built.isEmpty()) {
            return List.of(Component.translatable("gui.forgeweave.planner.pick_tool").withStyle(ChatFormatting.GRAY));
        }
        List<Component> lines = new ArrayList<>(StationText.toolStats(built));
        ToolTooltip.tierLine(registries, built).ifPresent(lines::add);
        lines.add(null);
        lines.add(Component.translatable("gui.forgeweave.tool_station.traits").withStyle(ChatFormatting.UNDERLINE));
        ToolMaterials materials = built.get(ForgeweaveDataComponents.TOOL_MATERIALS.get());
        List<Component> traits = materials == null ? List.of()
                : StationText.toolTraits(registries, materials, StationText.traitIdsOf(built), built);
        lines.addAll(traits.isEmpty()
                ? List.of(Component.translatable("gui.forgeweave.tool_station.no_traits").withStyle(ChatFormatting.GRAY))
                : traits);
        lines.add(null);
        lines.addAll(StationText.toolModifiers(built));
        if (entry().filter(ToolAssemblyRecipes::isLargeTool).isPresent()) {
            lines.add(null);
            lines.add(Component.translatable("gui.forgeweave.planner.forge_only").withStyle(ChatFormatting.GOLD));
        }
        return lines;
    }

    private void refreshChoices() {
        HolderLookup.Provider registries = registries();
        Optional<ToolAssemblyRecipes.Entry> entry = entry();
        if (pickingSlot < 0 || entry.isEmpty() || registries == null || plan == null) {
            choices = List.of();
            return;
        }
        String query = filter == null ? "" : filter.getValue().strip().toLowerCase(Locale.ROOT);
        List<Choice> list = new ArrayList<>();
        for (Identifier id : Blueprint.materialsFor(registries, entry.get(), pickingSlot)) {
            Component name = MaterialDisplay.name(registries, id);
            Material material = MaterialDisplay.lookup(registries, id).orElseThrow();
            // Name or any trait the material grants, so "jagged" finds every jagged material.
            StringBuilder search = new StringBuilder(name.getString().toLowerCase(Locale.ROOT));
            for (Component trait : StationText.traits(null, material.traits().all())) {
                search.append('\n').append(trait.getString().toLowerCase(Locale.ROOT));
            }
            if (!query.isEmpty() && !search.toString().contains(query)) {
                continue;
            }
            float value = sort == Sort.NAME ? 0.0F
                    : plan.with(pickingSlot, id).preview(registries).map(sort::of).orElse(0.0F);
            list.add(new Choice(id, name, value));
        }
        Comparator<Choice> byName = Comparator.comparing(choice -> choice.name().getString());
        list.sort(sort == Sort.NAME ? byName
                : Comparator.comparingDouble((Choice choice) -> -choice.value()).thenComparing(byName));
        choices = List.copyOf(list);
        pickerScroll = Math.clamp(pickerScroll, 0, Math.max(0, choices.size() - PICKER_ROWS));
    }

    private void cycleSort() {
        List<Sort> sorts = Sort.forTool(built.get(ForgeweaveDataComponents.ARMOR_STATS.get()) != null);
        sort = sorts.get((Math.max(0, sorts.indexOf(sort)) + 1) % sorts.size());
        if (sortButton != null) {
            sortButton.setMessage(sort.label());
        }
        refreshChoices();
    }

    // ------------------------------------------------------------------ bookmarks and codes

    private void save() {
        if (plan == null || nameBox == null) {
            return;
        }
        String name = nameBox.getValue().strip();
        if (name.isEmpty()) {
            name = built.getHoverName().getString();
        }
        PlannerBookmarks.add(name, plan.encode());
        status = Component.translatable("gui.forgeweave.planner.saved", name);
    }

    private void delete() {
        if (nameBox == null) {
            return;
        }
        String name = nameBox.getValue().strip();
        PlannerBookmarks.all().stream().filter(bookmark -> bookmark.name().equals(name)).findFirst()
                .ifPresent(bookmark -> {
                    PlannerBookmarks.remove(bookmark);
                    status = Component.translatable("gui.forgeweave.planner.deleted", name);
                });
    }

    private void togglePin() {
        if (plan == null) {
            return;
        }
        String code = plan.encode();
        boolean pinned = PlannerBookmarks.pinned().filter(code::equals).isPresent();
        PlannerBookmarks.pin(pinned ? null : code);
        status = Component.translatable(pinned ? "gui.forgeweave.planner.unpinned" : "gui.forgeweave.planner.pinned");
        refresh();
    }

    private void export() {
        if (plan == null || codeBox == null || minecraft == null) {
            return;
        }
        String code = plan.encode();
        codeBox.setValue(code);
        minecraft.keyboardHandler.setClipboard(code);
        status = Component.translatable("gui.forgeweave.planner.exported");
    }

    private void importCode() {
        if (codeBox == null) {
            return;
        }
        String code = codeBox.getValue().isBlank() && minecraft != null
                ? minecraft.keyboardHandler.getClipboard() : codeBox.getValue();
        load(code);
        if (status.getString().isEmpty()) {
            status = Component.translatable("gui.forgeweave.planner.imported");
        }
        refresh();
    }

    // ------------------------------------------------------------------ geometry

    private int gridRows() {
        return (tools.size() + GRID_COLUMNS - 1) / GRID_COLUMNS;
    }

    private int bookmarksTop() {
        return top + 12 + gridRows() * CELL + 4 + 36;
    }

    private int partsTop() {
        return top + 12 + PREVIEW_SIZE + 6;
    }

    private int columnB() {
        return left + COLUMN_A + GAP;
    }

    private int columnC() {
        return columnB() + COLUMN_B + GAP;
    }

    private int pickerTop() {
        return top + 46;
    }

    private int statsTop() {
        return pickingSlot >= 0 ? pickerTop() + PICKER_ROWS * ROW + 4 : top + 12;
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    // ------------------------------------------------------------------ rendering

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.text(font, title, left, top, TEXT, true);
        renderToolGrid(graphics, mouseX, mouseY);
        renderBookmarks(graphics, mouseX, mouseY);
        renderPreview(graphics);
        renderParts(graphics, mouseX, mouseY);
        if (pickingSlot >= 0) {
            renderPicker(graphics, mouseX, mouseY);
        }
        InfoPanel.render(graphics, font, columnC(), statsTop(), InfoPanel.WIDTH, top + TOTAL_H - 12 - statsTop(),
                InfoPanel.Style.WOOD, built.isEmpty() ? null : built.getHoverName(), statLines, statsScroll);
        graphics.text(font, status, left, top + TOTAL_H - 9, TEXT, true);
        renderHover(graphics, mouseX, mouseY);
    }

    private void renderToolGrid(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        ToolAssemblyRecipes.Entry selected = entry().orElse(null);
        for (int i = 0; i < tools.size(); i++) {
            int x = left + (i % GRID_COLUMNS) * CELL;
            int y = top + 12 + (i / GRID_COLUMNS) * CELL;
            ToolAssemblyRecipes.Entry tool = tools.get(i);
            graphics.fill(x, y, x + CELL - 1, y + CELL - 1, PANEL_FILL);
            if (tool == selected || inside(mouseX, mouseY, x, y, CELL, CELL)) {
                graphics.fill(x, y, x + CELL - 1, y + CELL - 1, tool == selected ? SELECTED_FILL : HOVER_FILL);
            }
            ToolStationScreen.renderToolLayers(graphics, tool, x + 1, y + 1);
        }
    }

    private void renderBookmarks(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int y = bookmarksTop();
        graphics.fill(left, y, left + COLUMN_A, y + BOOKMARK_ROWS * ROW + 2, PANEL_FILL);
        List<PlannerBookmarks.Bookmark> bookmarks = PlannerBookmarks.all();
        if (bookmarks.isEmpty()) {
            graphics.text(font, Component.translatable("gui.forgeweave.planner.no_bookmarks"),
                    left + 2, y + 2, 0xFF808080, false);
            return;
        }
        String pinned = PlannerBookmarks.pinned().orElse("");
        for (int row = 0; row < BOOKMARK_ROWS && bookmarkScroll + row < bookmarks.size(); row++) {
            PlannerBookmarks.Bookmark bookmark = bookmarks.get(bookmarkScroll + row);
            int rowY = y + 1 + row * ROW;
            if (inside(mouseX, mouseY, left, rowY, COLUMN_A, ROW)) {
                graphics.fill(left, rowY, left + COLUMN_A, rowY + ROW, HOVER_FILL);
            }
            String name = (bookmark.code().equals(pinned) ? "* " : "") + bookmark.name();
            graphics.text(font, font.plainSubstrByWidth(name, COLUMN_A - 4), left + 2, rowY + 2, TEXT, false);
        }
    }

    private void renderPreview(GuiGraphicsExtractor graphics) {
        int x = columnB() + (COLUMN_B - PREVIEW_SIZE) / 2;
        int y = top + 12;
        graphics.fill(columnB(), y, columnB() + COLUMN_B, y + PREVIEW_SIZE, PANEL_FILL);
        Optional<ToolAssemblyRecipes.Entry> entry = entry();
        if (entry.isEmpty() || plan == null) {
            return;
        }
        if (entry.get().constants().category() == ToolConstants.Category.ARMOR) {
            stand.render(graphics);
            return;
        }
        Blueprint current = plan;
        float scale = PREVIEW_SIZE / 16.0F;
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        ToolStationScreen.renderToolLayers(graphics, entry.get(), 0, 0, ToolStationPreview.layerColors(entry.get(),
                slot -> Blueprint.part(entry.get(), slot, current.materials().get(slot)),
                ForgeweaveItemColors::materialColor));
        graphics.pose().popMatrix();
    }

    private void renderParts(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Optional<ToolAssemblyRecipes.Entry> entry = entry();
        if (entry.isEmpty() || plan == null) {
            return;
        }
        HolderLookup.Provider registries = registries();
        for (int i = 0; i < entry.get().slotCount(); i++) {
            int x = columnB();
            int y = partsTop() + i * PART_ROW;
            graphics.fill(x, y, x + COLUMN_B, y + PART_ROW - 1, PANEL_FILL);
            if (i == pickingSlot || inside(mouseX, mouseY, x, y, COLUMN_B, PART_ROW)) {
                graphics.fill(x, y, x + COLUMN_B, y + PART_ROW - 1, i == pickingSlot ? SELECTED_FILL : HOVER_FILL);
            }
            ItemStack part = Blueprint.part(entry.get(), i, plan.materials().get(i));
            graphics.item(part, x + 1, y);
            Component name = MaterialDisplay.name(registries, plan.materials().get(i));
            graphics.text(font, name, x + 20, y + 5, TEXT, true);
        }
    }

    private void renderPicker(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int x = columnC();
        int y = pickerTop();
        graphics.fill(x, y, x + InfoPanel.WIDTH, y + PICKER_ROWS * ROW + 2, PANEL_FILL);
        if (choices.isEmpty()) {
            graphics.text(font, Component.translatable("gui.forgeweave.planner.no_matches"), x + 2, y + 2, 0xFF808080, false);
            return;
        }
        Identifier current = plan == null ? null : plan.materials().get(pickingSlot);
        for (int row = 0; row < PICKER_ROWS && pickerScroll + row < choices.size(); row++) {
            Choice choice = choices.get(pickerScroll + row);
            int rowY = y + 1 + row * ROW;
            if (choice.id().equals(current) || inside(mouseX, mouseY, x, rowY, InfoPanel.WIDTH, ROW)) {
                graphics.fill(x, rowY, x + InfoPanel.WIDTH, rowY + ROW,
                        choice.id().equals(current) ? SELECTED_FILL : HOVER_FILL);
            }
            graphics.text(font, choice.name(), x + 2, rowY + 2, TEXT, true);
            if (sort != Sort.NAME) {
                String value = StationText.formatNumber(choice.value());
                graphics.text(font, value, x + InfoPanel.WIDTH - 2 - font.width(value), rowY + 2, 0xFFB0B0B0, false);
            }
        }
    }

    private void renderHover(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        for (int i = 0; i < tools.size(); i++) {
            int x = left + (i % GRID_COLUMNS) * CELL;
            int y = top + 12 + (i / GRID_COLUMNS) * CELL;
            if (inside(mouseX, mouseY, x, y, CELL, CELL)) {
                graphics.setTooltipForNextFrame(font, new ItemStack(tools.get(i).tool().get()).getHoverName(), mouseX, mouseY);
                return;
            }
        }
        Style hovered = InfoPanel.hoveredStyle(font, columnC(), statsTop(), InfoPanel.WIDTH,
                top + TOTAL_H - 12 - statsTop(), !built.isEmpty(), statLines, statsScroll, mouseX, mouseY);
        if (hovered != null) {
            graphics.componentHoverEffect(font, hovered, mouseX, mouseY);
        }
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        for (int i = 0; i < tools.size(); i++) {
            if (inside(mouseX, mouseY, left + (i % GRID_COLUMNS) * CELL, top + 12 + (i / GRID_COLUMNS) * CELL, CELL, CELL)) {
                select(tools.get(i));
                return true;
            }
        }
        List<PlannerBookmarks.Bookmark> bookmarks = PlannerBookmarks.all();
        for (int row = 0; row < BOOKMARK_ROWS && bookmarkScroll + row < bookmarks.size(); row++) {
            if (inside(mouseX, mouseY, left, bookmarksTop() + 1 + row * ROW, COLUMN_A, ROW)) {
                PlannerBookmarks.Bookmark bookmark = bookmarks.get(bookmarkScroll + row);
                load(bookmark.code());
                if (nameBox != null) {
                    nameBox.setValue(bookmark.name());
                }
                refresh();
                return true;
            }
        }
        int slots = entry().map(ToolAssemblyRecipes.Entry::slotCount).orElse(0);
        for (int i = 0; i < slots; i++) {
            if (inside(mouseX, mouseY, columnB(), partsTop() + i * PART_ROW, COLUMN_B, PART_ROW)) {
                pickingSlot = pickingSlot == i ? -1 : i;
                pickerScroll = 0;
                refresh();
                return true;
            }
        }
        if (pickingSlot >= 0 && plan != null) {
            for (int row = 0; row < PICKER_ROWS && pickerScroll + row < choices.size(); row++) {
                if (inside(mouseX, mouseY, columnC(), pickerTop() + 1 + row * ROW, InfoPanel.WIDTH, ROW)) {
                    plan = plan.with(pickingSlot, choices.get(pickerScroll + row).id());
                    refresh();
                    return true;
                }
            }
        }
        return stand.mouseClicked(mouseX, mouseY);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        stand.mouseDragged(event.x());
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        stand.mouseReleased();
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int step = (int) -Math.signum(scrollY);
        if (pickingSlot >= 0 && inside(mouseX, mouseY, columnC(), pickerTop(), InfoPanel.WIDTH, PICKER_ROWS * ROW)) {
            pickerScroll = Math.clamp(pickerScroll + step, 0, Math.max(0, choices.size() - PICKER_ROWS));
            return true;
        }
        if (inside(mouseX, mouseY, left, bookmarksTop(), COLUMN_A, BOOKMARK_ROWS * ROW)) {
            bookmarkScroll = Math.clamp(bookmarkScroll + step, 0,
                    Math.max(0, PlannerBookmarks.all().size() - BOOKMARK_ROWS));
            return true;
        }
        if (inside(mouseX, mouseY, columnC(), statsTop(), InfoPanel.WIDTH, top + TOTAL_H - statsTop())) {
            int height = top + TOTAL_H - 12 - statsTop();
            statsScroll = Math.clamp(statsScroll + step, 0,
                    InfoPanel.maxScroll(font, InfoPanel.WIDTH, height, !built.isEmpty(), statLines));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
