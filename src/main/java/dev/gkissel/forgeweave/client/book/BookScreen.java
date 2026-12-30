package dev.gkissel.forgeweave.client.book;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.IntFunction;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.network.PacketDistributor;

import org.lwjgl.glfw.GLFW;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.client.book.BookPage.IconGridPage;
import dev.gkissel.forgeweave.client.book.BookPage.ListingPage;
import dev.gkissel.forgeweave.client.book.BookPage.MaterialPage;
import dev.gkissel.forgeweave.client.book.BookPage.ModifierPage;
import dev.gkissel.forgeweave.client.book.BookPage.SectionListPage;
import dev.gkissel.forgeweave.client.book.BookPage.StructurePage;
import dev.gkissel.forgeweave.client.book.BookPage.TextPage;
import dev.gkissel.forgeweave.client.book.BookPage.ToolPage;
import dev.gkissel.forgeweave.client.book.MaterialPageContent.Icon;
import dev.gkissel.forgeweave.client.book.MaterialPageContent.StatGroup;
import dev.gkissel.forgeweave.client.book.ModifyPageContent.Sprite;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.GuideBookItem;
import dev.gkissel.forgeweave.item.PartItem;
import dev.gkissel.forgeweave.item.SavedBookPagePayload;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.api.modifier.Modifier;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.modifier.ModifierLevelCost;
import dev.gkissel.forgeweave.modifier.ModifierRecipe;

/**
 * The guide book's screen, a 1:1 port of the 1.12 engine's chrome and flow (issue #430): Mantle's
 * {@code GuiBook} (branch {@code 1.12}, commit {@code 340a386af51a97efaac0e71a3f1ff87fb267efe9},
 * MIT -- NOTICE.md rows for the two derived sheets). The cover is {@code bookfront.png} tinted with
 * the appearance cover color under an untinted title plate; a spread is {@code book.png}'s 412x200
 * back tinted the same way with an untinted parchment leaf blitted per visible page; the page-turn,
 * returner and back-to-index arrows are {@code GuiArrow}'s sprites, tinted with the appearance
 * arrow colors and hit-tested at upstream's positions ({@link BookGeometry}). Navigation is
 * upstream's: the next arrow opens the cover onto the lone index leaf, arrows/left-right (or A/D)
 * keys/mouse wheel turn spreads, an index-row jump shows the returner arrow ({@code
 * go-to-page-rtn}), and every spread past the first carries the corner arrow back to the index.
 *
 * <p>One deviation from that parity (issue #1251): upstream's returner arrow remembers a single jump
 * ({@code oldPage}) and any arrow press forgets it, so turning one page after opening a material from
 * the A-Z list loses the way back to the list. Here {@link BookHistory} keeps every jump, the index
 * arrow's included, and turning pages leaves it alone. The arrow keeps upstream's art and position
 * and gains a tooltip, since upstream never says what it does.
 *
 * <p>Pages are fixed-size and never scroll, so a page whose content is taller than a leaf continues
 * onto further leaves: {@link #blocksOf} measures a page into indivisible blocks and
 * {@link BookLayout} fills leaves with them (issue #428). Upstream instead hand-splits its authored
 * content; Forgeweave's pages are generated from live registries, so the split is computed.
 *
 * <p>ponytail: this ports the chrome, geometry, navigation and the content layouts (issue #651:
 * {@code ContentTool}/{@code ContentModifier}/{@code ContentSectionList}/{@code ContentStructure});
 * Mantle's literal {@code BookElement} class tree stays unported -- the page kinds render through
 * the block model, which already carries upstream's actions ({@code go-to-page-rtn}), item
 * tooltips and cycling item slots, with the one stateful exception of the smeltery schematic's
 * {@link StructureElement}. The book's structure itself is data-driven ({@link BookStructure},
 * issue #651).
 */
public class BookScreen extends Screen {

    private static final ResourceLocation TEX_BOOK = ResourceLocation.fromNamespaceAndPath(
            Forgeweave.MODID, "textures/derived/gui/book/book.png");
    private static final ResourceLocation TEX_COVER = ResourceLocation.fromNamespaceAndPath(
            Forgeweave.MODID, "textures/derived/gui/book/bookfront.png");
    /** {@code ClientProxy.BOOK_MODIFY}: the tool/modifier pages' station-diagram sheet (issue #651). */
    private static final ResourceLocation TEX_MODIFY = ResourceLocation.fromNamespaceAndPath(
            Forgeweave.MODID, "textures/derived/gui/book/modify.png");

    private static final int PAGE_TEXT_W = BookLayout.PAGE_TEXT_W;
    private static final int PAGE_TEXT_H = BookLayout.PAGE_TEXT_H;

    private static final int TEXT_COLOR = 0xFF3F3F3F;
    private static final int TITLE_COLOR = 0xFF542D0B;

    /**
     * A listing row's bullet, and the whole row while hovered -- upstream {@code ElementListingLeft}
     * colours its prefix, and its text while hovered, "dark red" (vanilla {@code DARK_RED}, 0xAA0000).
     */
    private static final int LINK_COLOR = 0xFFAA0000;

    /**
     * The wash behind a hovered grid icon: {@code ElementPageIconLink.draw} fills
     * {@code appearance.hoverColor | (0x77 << 24)}, and Mantle's {@code AppearanceData.hoverColor}
     * default -- which Tinkers' {@code appearance.json} does not override -- is already
     * {@code 0x77EE541C}, so the or-in is a no-op and this is upstream's exact fill.
     */
    private static final int HOVER_COLOR = 0x77EE541C;

    /** {@code ContentPageIconList}'s default 20px icon cell and the 15px page inset it builds at. */
    private static final int GRID_CELL = 20;
    private static final int GRID_MARGIN = 15;

    /** {@code ElementItem.ITEM_SIZE_HARDCODED}: the cell one display-bar or slot icon occupies. */
    private static final int ITEM_SIZE = 16;

    /**
     * A {@link Region} that only carries hover text: upstream's {@code ElementItem}/{@code TextData}
     * tooltips, which are not links. Any non-negative target is a {@code go-to-page-rtn} jump.
     */
    private static final int NO_TARGET = -1;

    /** A mining ladder icon cell: the 16px item and a 2px gutter. */
    private static final int LADDER_CELL = 18;
    /** The gap an arrow fills between two runs of ladder icons. */
    private static final int LADDER_ARROW_W = 14;
    /** The faint wash behind the rung the cursor is in, under the per-icon {@link #HOVER_COLOR}. */
    private static final int LADDER_FOCUS_COLOR = 0x22EE541C;
    private static final int LADDER_RULE_COLOR = 0x40542D0B;
    private static final int LADDER_ARROW_COLOR = 0xFF8B6A4A;

    /** Draws one already-measured piece of a page at the origin it was laid out at. */
    @FunctionalInterface
    private interface Drawer {
        void draw(GuiGraphics graphics, int x, int y);
    }

    /**
     * A clickable area inside one block, positioned relative to the block's origin: upstream's
     * {@code go-to-page-rtn:} action, plus the hover text an icon link carries. Compared by
     * identity, so a drawer can ask "am I the hovered one?" without two identical rows shadowing
     * each other. The tooltip is a supplier so a cycling item slot ({@code ElementItem}'s reagent
     * cycle, issue #651) can name the stack currently shown; a fixed tooltip supplies a constant.
     * A tooltip is a list of lines, though most are one. {@code shown} is for a region that is only there
     * while its picture is, as the slots of a cycling plate are.
     */
    private record Region(int dx, int dy, int w, int h, int targetPage,
            @Nullable Supplier<List<Component>> tooltip, BooleanSupplier shown) {

        Region(int dx, int dy, int w, int h, int targetPage, @Nullable Supplier<List<Component>> tooltip) {
            this(dx, dy, w, h, targetPage, tooltip, () -> true);
        }

        static Region of(int dx, int dy, int w, int h, int targetPage, @Nullable Component tooltip) {
            return lines(dx, dy, w, h, targetPage, tooltip == null ? null : List.of(tooltip));
        }

        static Region lines(int dx, int dy, int w, int h, int targetPage, @Nullable List<Component> tooltip) {
            return new Region(dx, dy, w, h, targetPage, tooltip == null ? null : () -> tooltip);
        }
    }

    /**
     * The smallest piece of a page that must not be split across leaves: one wrapped body line, a
     * whole title, an image, a tool icon, one row of a listing or icon grid. {@link BookLayout}
     * sees only the height.
     */
    private record Block(int height, Drawer drawer, List<Region> regions) {
        Block(int height, Drawer drawer) {
            this(height, drawer, List.of());
        }
    }

    private final List<BookSection> sections;
    /** One block list per rendered leaf; a padding filler leaf ({@code BookLayout.FILLER}) is empty. */
    private final List<List<Block>> slots = new ArrayList<>();
    /** The data-driven appearance ({@code assets/forgeweave/book/appearance.json}, issue #651). */
    private final BookStructure.Appearance appearance = BookStructure.load().appearance();

    /** -1 is the closed cover; spread s shows slots {@code 2s-1} (none for s=0) and {@code 2s}. */
    private int spread = -1;
    /** Where the returner arrow leads. Lives as long as the screen, so a resize keeps it and reopening drops it. */
    private final BookHistory history = new BookHistory();

    /** For each source page, the slot its first leaf became -- what a listing link jumps to. */
    private int[] pageFirstSlot = new int[0];

    /** For each slot, the source page it renders ({@code -1} for the index leaf) -- what a bookmark names. */
    private int[] slotPage = new int[0];

    /**
     * Where a cross-reference lands (issue #1104): the book-global page index of each material's
     * own page and of each trait family's reference entry. Built in {@link #init} before anything
     * is measured, because a material page's alloy inputs and trait lines are links to pages that
     * may sit in a later section -- the listing pages get the same arithmetic from
     * {@code sectionStartPage}, but only for links inside their own section.
     */
    private final Map<ResourceLocation, Integer> materialPages = new HashMap<>();
    private final Map<String, Integer> traitFamilyPages = new HashMap<>();

    /**
     * The hand holding the book this screen was opened from, so closing can bookmark the open page
     * on it (issue #623); {@code null} when the screen was opened without an item (the screenshot
     * harness), which saves nothing -- upstream {@code GuiBook} likewise takes a nullable item.
     */
    @Nullable
    private final InteractionHand hand;

    /**
     * The bookmark read off the item, applied once the first {@link #init} has laid the pages out
     * -- upstream's constructor {@code openPage(book.findPageNumber(...))} call. Consumed on use so
     * a window resize re-runs {@code init} without yanking the reader back.
     */
    @Nullable
    private String pendingBookmark;

    /** {@link #pointAt}'s held cursor in screen coordinates, or {@code null} to follow the mouse. */
    @Nullable
    private int[] pointer;

    /** The link under the cursor as of the last {@link #render}; drives hover styling and tooltips. */
    @Nullable
    private Region hovered;

    /**
     * The structure pages' interactive areas (issue #651): the whole-element drag surface and the
     * refresh-arrow animation toggle, keyed by the identity of the {@link Region} they registered
     * in their block. Rebuilt with the layout in {@link #init}.
     */
    private final Map<Region, StructureElement> structureBodies = new IdentityHashMap<>();
    private final Map<Region, StructureElement> structureToggles = new IdentityHashMap<>();

    /** The structure the mouse is currently turning, upstream {@code ElementStructure.lastClick}. */
    @Nullable
    private StructureElement draggedStructure;

    /**
     * Frames drawn since the screen opened. Mantle's {@code ElementItem} advances its cycling stack
     * every {@code ITEM_SWITCH_TICKS} draws, not every game tick, so a cycling icon reads this.
     */
    private int frame;

    public BookScreen(List<BookSection> sections) {
        this(sections, "", null);
    }

    /**
     * @param bookmark the {@code section.page} saved on the book item, or {@code ""} for the cover
     * @param hand     the hand holding the book, or {@code null} when no item backs this screen
     */
    public BookScreen(List<BookSection> sections, String bookmark, @Nullable InteractionHand hand) {
        super(Component.translatable(BookContent.TITLE));
        this.sections = sections;
        this.pendingBookmark = bookmark.isEmpty() ? null : bookmark;
        this.hand = hand;
    }

    /**
     * Measures every page into blocks and lays them out into slots (issue #428). Runs here rather
     * than in the constructor because measuring needs {@link #font}, which {@link Screen#init} sets;
     * the result depends only on the content, so a resize rebuilds an identical layout.
     */
    @Override
    protected void init() {
        super.init();
        this.structureBodies.clear();
        this.structureToggles.clear();
        this.draggedStructure = null;
        indexCrossReferences();
        List<List<Block>> blocks = new ArrayList<>();
        int[] sectionStartPage = new int[this.sections.size()];
        for (int i = 0; i < this.sections.size(); i++) {
            sectionStartPage[i] = blocks.size();
            for (BookPage page : this.sections.get(i).pages()) {
                // The A to Z copy of a material page shares the blocks its stage page was measured into.
                blocks.add(page instanceof BookPage.MaterialByNamePage copy
                        ? blocks.get(this.materialPages.get(copy.page().id())) : blocksOf(page, sectionStartPage[i]));
            }
        }

        // The padding transformer (issue #651): filler leaves so every section after the index
        // starts on a left leaf.
        List<BookLayout.Slot> leaves = BookLayout.paginate(
                blocks.stream().map(page -> page.stream().map(Block::height).toList()).toList(), PAGE_TEXT_H);
        // A modifier whose picture does not fit under its text starts there too, so that the two face each other.
        List<BookPage> pages = this.sections.stream().flatMap(section -> section.pages().stream()).toList();
        Set<Integer> onLeftLeaves = BookLayout.longPages(leaves);
        onLeftLeaves.removeIf(page -> !(pages.get(page) instanceof BookPage.ModifierPage));
        Arrays.stream(sectionStartPage).forEach(onLeftLeaves::add);
        List<BookLayout.Slot> laid = BookLayout.padToLeftLeaves(leaves, onLeftLeaves);

        this.slots.clear();
        this.slotPage = new int[laid.size()];
        for (int i = 0; i < laid.size(); i++) {
            BookLayout.Slot slot = laid.get(i);
            this.slotPage[i] = slot.page();
            this.slots.add(slot.page() < 0 ? List.of()
                    : blocks.get(slot.page()).subList(slot.firstBlock(), slot.firstBlock() + slot.blockCount()));
        }
        this.pageFirstSlot = new int[blocks.size()];
        for (int page = 0; page < blocks.size(); page++) {
            this.pageFirstSlot[page] = BookLayout.firstSlotOf(laid, page);
        }
        this.spread = Math.min(this.spread, lastSpread());
        this.history.clamp(lastSpread());

        // Upstream's constructor ends with openPage(book.findPageNumber(savedPage)) -- applied
        // here instead because resolving a bookmark to a spread needs the layout above (#623).
        if (this.pendingBookmark != null) {
            String bookmark = this.pendingBookmark;
            this.pendingBookmark = null;
            int page = SavedPage.find(this.sections, bookmark);
            if (page >= 0) {
                this.spread = BookGeometry.spreadOf(this.pageFirstSlot[page]);
            }
        }
    }

    /** Opens the book straight onto a spread -- the screenshot harness's entry point. */
    public void openSpread(int spread) {
        this.spread = Math.min(spread, lastSpread());
    }

    /**
     * Holds the cursor at a point on one leaf, in that leaf's own coordinates, for a harness capture
     * of a hover state and its tooltip. A headless capture has no real cursor to move.
     */
    public void pointAt(boolean rightLeaf, int leafX, int leafY) {
        this.pointer = new int[] {
                (rightLeaf ? BookGeometry.rightPageX(this.width) : BookGeometry.leftPageX(this.width)) + leafX,
                BookGeometry.pageY(this.height) + leafY};
    }

    /** Turns {@code spreads} spreads past the current one, for a harness capture of a page's continuation. */
    public void turnForward(int spreads) {
        openSpread(spread + spreads);
    }

    /**
     * Upstream {@code GuiBook#onGuiClosed} (issue #623): bookmark the page left open on the book
     * item -- {@code ""} from the cover, so the bookmark clears, else the left leaf's page (the
     * index leaf as {@link SavedPage#INDEX}). {@code SavedBookPagePayload#apply} writes the
     * client's copy (upstream's {@code BookHelper.writeSavedPage}) and the payload has the server
     * write the authoritative one (upstream's {@code PacketUpdateSavedPage}); both only ever touch
     * a held guide book, so nothing is sent when the hand holds something else by now.
     */
    @Override
    public void removed() {
        if (this.hand != null && this.minecraft != null && this.minecraft.player != null
                && this.minecraft.player.getItemInHand(this.hand).getItem() instanceof GuideBookItem) {
            String bookmark = bookmark();
            SavedBookPagePayload.apply(this.minecraft.player, this.hand, bookmark);
            PacketDistributor.sendToServer(new SavedBookPagePayload(this.hand, bookmark));
        }
        super.removed();
    }

    /**
     * The bookmark for the current spread -- what upstream saves for {@code this.page}: the left
     * leaf's page, or the right leaf's when the left one carries none (upstream's
     * {@code findPage(...) == null} fallback; here that is the first spread's missing left leaf
     * and a padding filler).
     */
    private String bookmark() {
        if (this.spread < 0) {
            return "";
        }
        int slot = this.spread == 0 ? 0 : BookGeometry.leftSlot(this.spread);
        if (slot >= this.slotPage.length) {
            return "";
        }
        if (this.slotPage[slot] < 0) {
            slot = BookGeometry.rightSlot(this.spread);
            if (slot >= this.slotPage.length || this.slotPage[slot] < 0) {
                return "";
            }
        }
        return SavedPage.name(this.sections, this.slotPage[slot]);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int lastSpread() {
        return BookGeometry.lastSpread(this.slots.size());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (this.pointer != null) {
            mouseX = this.pointer[0];
            mouseY = this.pointer[1];
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        this.frame++;
        this.hovered = regionAt(mouseX, mouseY);
        // Upstream applies the structure drag at the top of ElementStructure.draw, every frame the
        // button stays down, against the cursor's current offset from where it went down.
        if (this.draggedStructure != null) {
            this.draggedStructure.drag(mouseX, mouseY);
        }
        if (this.spread < 0) {
            renderCover(graphics);
        } else {
            renderSpread(graphics);
        }
        renderArrows(graphics, mouseX, mouseY);
        if (this.hovered != null && this.hovered.tooltip() != null) {
            graphics.renderComponentTooltip(this.font, this.hovered.tooltip().get(), mouseX, mouseY);
        } else if (overBackArrow(mouseX, mouseY)) {
            graphics.renderTooltip(this.font, Component.translatable("book.forgeweave.arrow.back"), mouseX, mouseY);
        }
    }

    /**
     * The link under the cursor, or {@code null} -- {@code BookElement.isHovered} over the two
     * visible leaves. Walks the same cursor arithmetic {@link #renderSlot} draws with, so
     * hit-testing carries no state over from the last frame, and a region the page scissor clipped
     * away is not clickable either.
     */
    @Nullable
    private Region regionAt(double mouseX, double mouseY) {
        if (this.spread < 0) {
            return null;
        }
        int top = BookGeometry.pageY(this.height);
        Region left = regionIn(BookGeometry.leftSlot(this.spread), BookGeometry.leftPageX(this.width),
                top, mouseX, mouseY);
        return left != null ? left
                : regionIn(BookGeometry.rightSlot(this.spread), BookGeometry.rightPageX(this.width),
                        top, mouseX, mouseY);
    }

    @Nullable
    private Region regionIn(int slotIndex, int x, int top, double mouseX, double mouseY) {
        if (slotIndex < 0 || slotIndex >= this.slots.size()) {
            return null;
        }
        int cursor = top;
        for (Block block : this.slots.get(slotIndex)) {
            for (Region region : block.regions()) {
                int rx = x + region.dx();
                int ry = cursor + region.dy();
                if (mouseX >= rx && mouseX < rx + region.w() && mouseY >= ry && mouseY < ry + region.h()
                        && ry >= top && ry + region.h() <= top + PAGE_TEXT_H && region.shown().getAsBoolean()) {
                    return region;
                }
            }
            cursor += block.height();
        }
        return null;
    }

    /**
     * Upstream's cover: {@code bookfront.png}'s base tinted with the cover color, the title plate
     * untinted over it, then the title at 2.5x (2x once it outgrows 67px) and the subtitle at 1.5x
     * (smaller when it would run off the cover, see {@link BookLayout#COVER_SUBTITLE_W}), both gold
     * with a shadow, at {@code GuiBook.drawScreen}'s exact offsets.
     */
    private void renderCover(GuiGraphics graphics) {
        int x = this.width / 2 - BookGeometry.PAGE_WIDTH_UNSCALED / 2;
        int y = BookGeometry.spreadTop(this.height);

        setColor(graphics, this.appearance.coverColor());
        chromeBlit(graphics, TEX_COVER, x, y, 0, 0,
                BookGeometry.PAGE_WIDTH_UNSCALED, BookGeometry.PAGE_HEIGHT_UNSCALED);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        chromeBlit(graphics, TEX_COVER, x, y, 0, BookGeometry.PAGE_HEIGHT_UNSCALED,
                BookGeometry.PAGE_WIDTH_UNSCALED, BookGeometry.PAGE_HEIGHT_UNSCALED);

        Component title = Component.translatable(this.appearance.title());
        float scale = this.font.width(title) <= 67 ? 2.5F : 2F;
        graphics.pose().pushPose();
        graphics.pose().scale(scale, scale, 1F);
        graphics.drawString(this.font, title,
                (int) ((this.width / 2) / scale + 3 - this.font.width(title) / 2),
                (int) ((this.height / 2 - this.font.lineHeight / 2) / scale - 4),
                BookGeometry.COVER_TEXT_COLOR, true);
        graphics.pose().popPose();

        Component subtitle = Component.translatable(this.appearance.subtitle());
        float subtitleScale = BookLayout.fitScale(this.font.width(subtitle), BookLayout.COVER_SUBTITLE_W,
                BookLayout.COVER_SUBTITLE_SCALE);
        graphics.pose().pushPose();
        graphics.pose().scale(subtitleScale, subtitleScale, 1F);
        graphics.drawString(this.font, subtitle,
                (int) ((this.width / 2) / subtitleScale + 7 - this.font.width(subtitle) / 2),
                (int) ((this.height / 2 + 100 - this.font.lineHeight * 2) / subtitleScale),
                BookGeometry.COVER_TEXT_COLOR, true);
        graphics.pose().popPose();
    }

    /** Upstream's spread: the cover-tinted 412x200 back, then one untinted parchment leaf per visible slot. */
    private void renderSpread(GuiGraphics graphics) {
        int left = BookGeometry.spreadLeft(this.width);
        int top = BookGeometry.spreadTop(this.height);

        setColor(graphics, this.appearance.coverColor());
        chromeBlit(graphics, TEX_BOOK, left, top, 0, 0,
                BookGeometry.PAGE_WIDTH_UNSCALED * 2, BookGeometry.PAGE_HEIGHT_UNSCALED);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);

        int leftSlot = BookGeometry.leftSlot(this.spread);
        if (leftSlot >= 0) {
            chromeBlit(graphics, TEX_BOOK, left, top, 0, BookGeometry.PAGE_HEIGHT_UNSCALED,
                    BookGeometry.PAGE_WIDTH_UNSCALED, BookGeometry.PAGE_HEIGHT_UNSCALED);
            renderSlot(graphics, leftSlot, BookGeometry.leftPageX(this.width), BookGeometry.pageY(this.height));
        }
        int rightSlot = BookGeometry.rightSlot(this.spread);
        if (rightSlot < this.slots.size()) {
            chromeBlit(graphics, TEX_BOOK, this.width / 2, top, BookGeometry.PAGE_WIDTH_UNSCALED,
                    BookGeometry.PAGE_HEIGHT_UNSCALED, BookGeometry.PAGE_WIDTH_UNSCALED,
                    BookGeometry.PAGE_HEIGHT_UNSCALED);
            renderSlot(graphics, rightSlot, BookGeometry.rightPageX(this.width), BookGeometry.pageY(this.height));
        }
    }

    private void renderSlot(GuiGraphics graphics, int slotIndex, int x, int y) {
        graphics.enableScissor(x, y, x + PAGE_TEXT_W, y + PAGE_TEXT_H);
        int cursor = y;
        for (Block block : this.slots.get(slotIndex)) {
            block.drawer().draw(graphics, x, cursor);
            cursor += block.height();
        }
        graphics.disableScissor();
        // Upstream: pNum centred at PAGE_WIDTH/2, PAGE_HEIGHT - 10, 0xFFAAAAAA, no shadow.
        String number = String.valueOf(BookGeometry.pageNumber(slotIndex));
        graphics.drawString(this.font, number,
                x + BookGeometry.PAGE_WIDTH / 2 - this.font.width(number) / 2,
                y + BookGeometry.PAGE_HEIGHT - 10, BookGeometry.PAGE_NUMBER_COLOR, false);
    }

    private void renderArrows(GuiGraphics graphics, int mouseX, int mouseY) {
        boolean cover = this.spread < 0;
        if (hasNext()) {
            drawArrow(graphics, BookGeometry.nextArrowX(this.width, cover), BookGeometry.arrowY(this.height),
                    BookGeometry.ARROW_NEXT_U, BookGeometry.ARROW_NEXT_V,
                    BookGeometry.ARROW_W, BookGeometry.ARROW_H, mouseX, mouseY);
        }
        if (cover) {
            return;
        }
        if (hasPrev()) {
            drawArrow(graphics, BookGeometry.prevArrowX(this.width), BookGeometry.arrowY(this.height),
                    BookGeometry.ARROW_PREV_U, BookGeometry.ARROW_PREV_V,
                    BookGeometry.ARROW_W, BookGeometry.ARROW_H, mouseX, mouseY);
        }
        if (hasBack()) {
            drawArrow(graphics, BookGeometry.backArrowX(this.width), BookGeometry.backArrowY(this.height),
                    BookGeometry.ARROW_BACK_U, BookGeometry.ARROW_BACK_V,
                    BookGeometry.ARROW_W, BookGeometry.ARROW_H, mouseX, mouseY);
        }
        if (hasIndexArrow()) {
            drawArrow(graphics, BookGeometry.indexArrowX(this.width), BookGeometry.indexArrowY(this.height),
                    BookGeometry.ARROW_INDEX_U, BookGeometry.ARROW_INDEX_V,
                    BookGeometry.ARROW_INDEX_SIZE, BookGeometry.ARROW_INDEX_SIZE, mouseX, mouseY);
        }
    }

    /** {@code GuiArrow.drawButton}: the sprite from book.png, tinted with the arrow (or hover) color. */
    private void drawArrow(GuiGraphics graphics, int x, int y, int u, int v, int w, int h,
            int mouseX, int mouseY) {
        boolean hovered = mouseX >= x && mouseY >= y && mouseX < x + w && mouseY < y + h;
        setColor(graphics, hovered ? BookGeometry.ARROW_HOVER_COLOR : BookGeometry.ARROW_COLOR);
        chromeBlit(graphics, TEX_BOOK, x, y, u, v, w, h);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /**
     * A chrome-sheet blit with blending guaranteed on -- {@code GuiBook.drawScreen} leads with
     * {@code enableAlpha()/enableBlend()} and re-establishes GL state before each page. The sheets'
     * anti-aliased edge pixels need real alpha blending, and the GL blend state at blit time is
     * whatever the last draw (text rendering included) left behind.
     */
    private static void chromeBlit(GuiGraphics graphics, ResourceLocation tex, int x, int y,
            int u, int v, int w, int h) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(tex, x, y, u, v, w, h, BookGeometry.TEX_SIZE, BookGeometry.TEX_SIZE);
    }

    private static void setColor(GuiGraphics graphics, int rgb) {
        graphics.setColor(((rgb >> 16) & 0xff) / 255.0F, ((rgb >> 8) & 0xff) / 255.0F,
                (rgb & 0xff) / 255.0F, 1.0F);
    }

    /**
     * Walks the whole page tree once, recording the book-global index of every material page and
     * every trait reference entry, so the blocks measured right after can link to them. The index
     * here is the same running count {@link #init}'s measuring loop produces, since every page
     * contributes exactly one entry to it.
     */
    private void indexCrossReferences() {
        this.materialPages.clear();
        this.traitFamilyPages.clear();
        int page = 0;
        for (BookSection section : this.sections) {
            for (BookPage content : section.pages()) {
                if (content instanceof MaterialPage material) {
                    this.materialPages.put(material.id(), page);
                } else if (content instanceof BookPage.TraitPage trait) {
                    this.traitFamilyPages.put(trait.family().path(), page);
                }
                page++;
            }
        }
    }

    /** The page a trait id's reference entry sits on, or {@link #NO_TARGET} if it has none. */
    private int traitTarget(ResourceLocation trait) {
        return this.traitFamilyPages.getOrDefault(BookTraits.familyOf(trait), NO_TARGET);
    }

    /**
     * Measures one page into the blocks {@link BookLayout} then spreads across leaves. A page's
     * title, image and tool icon are its leading blocks, so a continuation leaf -- which starts
     * part-way down the list -- never repeats them, exactly as upstream's hand-split
     * {@code welcome2.json} carries an empty title.
     */
    private List<Block> blocksOf(BookPage page, int sectionStartPage) {
        List<Block> blocks = new ArrayList<>();
        if (page instanceof SectionListPage sectionList) {
            sectionListBlock(blocks, sectionList.links(), sectionStartPage);
        } else if (page instanceof ListingPage listing) {
            listingBlocks(blocks, listing.titleKey(), listing.links(), sectionStartPage);
        } else if (page instanceof IconGridPage grid) {
            iconGridBlocks(blocks, grid.titleKey(), grid.links(), sectionStartPage);
        } else if (page instanceof TextPage text) {
            titleBlock(blocks, Component.translatable(text.titleKey()));
            ResourceLocation image = text.image();
            if (image != null) {
                int imageH = PAGE_TEXT_W * 9 / 16;
                blocks.add(new Block(imageH + 4, (graphics, x, y) ->
                        graphics.blit(image, x, y, PAGE_TEXT_W, imageH, 0, 0, 854, 480, 854, 480)));
            }
            if (!text.items().isEmpty()) {
                blocks.add(itemRowBlock(text.items()));
            }
            bodyBlocks(blocks, Component.translatable(text.textKey()));
            if (text.ladder() != null) {
                ladderBlocks(blocks, text.ladder());
            }
        } else if (page instanceof StructurePage structure) {
            structureBlocks(blocks, structure);
        } else if (page instanceof ToolPage tool) {
            toolBlocks(blocks, tool.tool());
        } else if (page instanceof MaterialPage material) {
            materialBlocks(blocks, material);
        } else if (page instanceof BookPage.TraitPage trait) {
            traitBlocks(blocks, trait.family());
        } else if (page instanceof ModifierPage modifier) {
            modifierBlocks(blocks, modifier.id());
        }
        return List.copyOf(blocks);
    }

    /**
     * The mining ladder diagram ({@link MiningLadder}): one indivisible block per rung, so a rung
     * never splits across leaves.
     */
    private void ladderBlocks(List<Block> blocks, MiningLadder ladder) {
        HolderLookup.Provider registries = registries();
        if (registries == null) {
            return;
        }
        blocks.add(new Block(4, (graphics, x, y) -> {
        }));
        for (MiningLadder.Rung rung : ladder.rungs()) {
            blocks.add(rungBlock(registries, rung));
        }
    }

    /**
     * One rung: its name and a rule, then left to right the heads that reach it, an arrow into a
     * pickaxe built from the first head, and an arrow into the ores that pickaxe opens, wrapping
     * under the first ore when they do not fit, and under the icons a sentence saying what the
     * level mines and how to reach the next one. Every icon explains itself on hover and a head
     * jumps to its material page. The last region spans the whole rung, so the cursor anywhere in
     * it, gaps included, lifts the rung without flickering between icons.
     */
    private Block rungBlock(HolderLookup.Provider registries, MiningLadder.Rung rung) {
        int rowY = this.font.lineHeight + 2;
        List<ItemStack> icons = new ArrayList<>();
        List<Region> regions = new ArrayList<>();
        int cx = 0;
        for (ResourceLocation head : rung.heads()) {
            icons.add(MiningLadder.headIcon(registries, head));
            regions.add(Region.lines(cx, rowY, LADDER_CELL, LADDER_CELL,
                    this.materialPages.getOrDefault(head, NO_TARGET),
                    MiningLadder.headTooltip(registries, head, rung.tier())));
            cx += LADDER_CELL;
        }
        int headsEnd = cx;
        int pickX = headsEnd + LADDER_ARROW_W;
        ItemStack pick = MiningLadder.pickaxe(registries, rung);
        icons.add(pick);
        regions.add(Region.lines(pickX, rowY, LADDER_CELL, LADDER_CELL, NO_TARGET,
                MiningLadder.pickaxeTooltip(pick, rung.tier())));
        int oreX = pickX + LADDER_CELL + LADDER_ARROW_W;
        int columns = Math.max(1, (PAGE_TEXT_W - oreX) / LADDER_CELL);
        for (int i = 0; i < rung.ores().size(); i++) {
            MiningLadder.Ore ore = rung.ores().get(i);
            ItemStack stack = MiningLadder.oreIcon(ore);
            icons.add(stack);
            regions.add(Region.lines(oreX + (i % columns) * LADDER_CELL, rowY + (i / columns) * LADDER_CELL,
                    LADDER_CELL, LADDER_CELL, NO_TARGET, MiningLadder.oreTooltip(ore, stack)));
        }
        int rows = Math.max(1, (rung.ores().size() + columns - 1) / columns);
        int noteY = rowY + rows * LADDER_CELL + 1;
        List<FormattedCharSequence> note = this.font.split(MiningLadder.note(rung), PAGE_TEXT_W);
        int height = noteY + note.size() * (this.font.lineHeight + 1) + 6;
        regions.add(Region.of(0, 0, PAGE_TEXT_W, height - 2, NO_TARGET, null));

        Component name = MiningLadder.tierName(rung.tier()).copy().withStyle(ChatFormatting.BOLD);
        List<Region> rungRegions = List.copyOf(regions);
        List<ItemStack> stacks = List.copyOf(icons);
        int arrowY = rowY + LADDER_CELL / 2;
        return new Block(height, (graphics, x, y) -> {
            boolean focused = rungRegions.stream().anyMatch(region -> region == this.hovered);
            if (focused) {
                graphics.fill(x - 2, y - 2, x + PAGE_TEXT_W, y + height - 2, LADDER_FOCUS_COLOR);
            }
            graphics.drawString(this.font, name, x, y, focused ? LINK_COLOR : TITLE_COLOR, false);
            graphics.fill(x + this.font.width(name) + 4, y + 4, x + PAGE_TEXT_W, y + 5, LADDER_RULE_COLOR);
            for (int i = 0; i < stacks.size(); i++) {
                Region region = rungRegions.get(i);
                int ix = x + region.dx();
                int iy = y + region.dy();
                if (this.hovered == region) {
                    graphics.fill(ix, iy, ix + LADDER_CELL, iy + LADDER_CELL, HOVER_COLOR);
                }
                graphics.renderItem(stacks.get(i), ix + 1, iy + 1);
            }
            ladderArrow(graphics, x + headsEnd + 2, y + arrowY);
            ladderArrow(graphics, x + pickX + LADDER_CELL + 2, y + arrowY);
            for (int i = 0; i < note.size(); i++) {
                graphics.drawString(this.font, note.get(i), x, y + noteY + i * (this.font.lineHeight + 1),
                        TEXT_COLOR, false);
            }
        }, rungRegions);
    }

    /**
     * A text page's row of item icons, each naming itself on hover; wraps when it does not fit
     * one line. One indivisible block, like a ladder rung.
     */
    private Block itemRowBlock(List<ResourceLocation> items) {
        int columns = Math.max(1, PAGE_TEXT_W / LADDER_CELL);
        List<ItemStack> stacks = items.stream()
                .map(id -> new ItemStack(BuiltInRegistries.ITEM.get(id)))
                .toList();
        List<Region> regions = new ArrayList<>();
        for (int i = 0; i < stacks.size(); i++) {
            regions.add(Region.of((i % columns) * LADDER_CELL, (i / columns) * LADDER_CELL,
                    LADDER_CELL, LADDER_CELL, NO_TARGET, stacks.get(i).getHoverName()));
        }
        int rows = (stacks.size() + columns - 1) / columns;
        List<Region> rowRegions = List.copyOf(regions);
        return new Block(rows * LADDER_CELL + 4, (graphics, x, y) -> {
            for (int i = 0; i < stacks.size(); i++) {
                Region region = rowRegions.get(i);
                int ix = x + region.dx();
                int iy = y + region.dy();
                if (this.hovered == region) {
                    graphics.fill(ix, iy, ix + LADDER_CELL, iy + LADDER_CELL, HOVER_COLOR);
                }
                graphics.renderItem(stacks.get(i), ix + 1, iy + 1);
            }
        }, rowRegions);
    }

    /** A 10px right-pointing arrow centred on {@code cy}: a 2px shaft and a 4-column head. */
    private static void ladderArrow(GuiGraphics graphics, int x, int cy) {
        graphics.fill(x, cy - 1, x + 6, cy + 1, LADDER_ARROW_COLOR);
        for (int i = 0; i < 4; i++) {
            graphics.fill(x + 6 + i, cy - 4 + i, x + 7 + i, cy + 4 - i, LADDER_ARROW_COLOR);
        }
    }

    /**
     * Upstream {@code ContentStructure#build} (issue #651): the shipped structure page has no
     * title and no text, so the {@link StructureElement} takes the whole leaf -- one indivisible
     * full-height block, which the paginator gives its own leaf, matching upstream's
     * {@code PAGE_WIDTH} x {@code PAGE_HEIGHT - 10} element. Since the structure is taller than
     * one layer, the refresh-arrow animation toggle sits at the page's top-right
     * ({@code showButtons = size[1] > 1}, {@code ElementAnimationToggle} at
     * {@code PAGE_WIDTH - REFRESH.w, 0}), tinted with the appearance structure-button colours and
     * green while toggled on. The whole element is a drag surface; the toggle region is listed
     * first so it wins the hit-test over it.
     */
    private void structureBlocks(List<Block> blocks, StructurePage page) {
        StructureElement element = new StructureElement(page.structure(), PAGE_TEXT_W, PAGE_TEXT_H);
        Region body = new Region(0, 0, PAGE_TEXT_W, PAGE_TEXT_H, NO_TARGET, null);
        this.structureBodies.put(body, element);
        Region toggle = null;
        if (page.structure().height() > 1) {
            toggle = new Region(PAGE_TEXT_W - BookGeometry.REFRESH_SIZE, 0,
                    BookGeometry.REFRESH_SIZE, BookGeometry.REFRESH_SIZE, NO_TARGET, null);
            this.structureToggles.put(toggle, element);
        }
        Region toggleRegion = toggle;
        List<Region> regions = toggle == null ? List.of(body) : List.of(toggle, body);
        blocks.add(new Block(PAGE_TEXT_H, (graphics, x, y) -> {
            element.render(graphics, x, y);
            if (toggleRegion != null) {
                int tint = element.animating() ? BookGeometry.STRUCTURE_BUTTON_TOGGLED_COLOR
                        : this.hovered == toggleRegion ? BookGeometry.STRUCTURE_BUTTON_HOVER_COLOR
                                : BookGeometry.STRUCTURE_BUTTON_COLOR;
                setColor(graphics, tint);
                chromeBlit(graphics, TEX_BOOK, x + toggleRegion.dx(), y + toggleRegion.dy(),
                        BookGeometry.REFRESH_U, BookGeometry.REFRESH_V,
                        BookGeometry.REFRESH_SIZE, BookGeometry.REFRESH_SIZE);
                graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            }
        }, regions));
    }

    /**
     * Upstream {@code ContentTool#build} (issue #651): the tool's name, the modify-station diagram
     * (the tool assembled from demo materials at the centre of the five-part slot ring, its parts
     * around it at upstream's offsets), its description text, then the underlined "Properties:"
     * bullet list ({@code tool.properties} + the per-tool {@code properties} array, ported to
     * {@code <tool>.property.<n>} lang keys and collected while they exist -- a tool with no ported
     * properties simply has no list, upstream's own {@code properties.length > 0} gate).
     *
     * <p>Deviation: upstream pins the diagram to the page's bottom-right corner beside the text;
     * this engine paginates a single column (issue #428), so the diagram is a centred block instead.
     * Issue #750: it used to come last, after the description and properties, so a tool with enough
     * text to fill a leaf pushed the diagram onto the facing page alone -- the entry read as an
     * unrelated description page and image page. The diagram now sits right after the title, the
     * pair's combined height ({@link #toolDiagramBlock} plus one title line) well inside
     * {@link BookLayout#PAGE_TEXT_H}, so the title and the diagram can never land on different
     * leaves; only the description/properties tail ever spills onto a continuation leaf.
     */
    private void toolBlocks(List<Block> blocks, Item tool) {
        titleBlock(blocks, tool.getDescription());
        ToolAssemblyRecipes.ENTRIES.stream()
                .filter(entry -> entry.tool().get() == tool)
                .findFirst()
                .ifPresent(entry -> toolDiagramBlock(blocks, entry));
        bodyBlocks(blocks, Component.translatable(tool.getDescriptionId() + ".description"));
        // The lumber axe's last bullet is its sneak rule: ending the run there hides it while the rule is off.
        boolean noSneak = tool == ForgeweaveItems.TOOL_LUMBERAXE.get()
                && !ForgeweaveConfig.enabled(ForgeweaveConfig.LUMBER_AXE_SNEAK);
        bulletBlocks(blocks, ModifyPageContent.TOOL_PROPERTIES_TITLE,
                i -> noSneak && i == ModifyPageContent.LUMBER_AXE_SNEAK_PROPERTY ? ""
                        : ModifyPageContent.toolPropertyKey(tool.getDescriptionId(), i));
    }

    /**
     * Upstream {@code ContentModifier#build} (issue #651): the modifier's name in its own colour
     * ({@code CustomFontColor.encodeColor(color)}, Forgeweave's {@code ForgeweaveModifiers#color}),
     * the description, the underlined "Effects:" bullet list ({@code modifier.effect} +
     * {@code effects}, ported to {@code modifier.<id>.effect.<n>} keys), then the diagram: a demo
     * tool representative of what the modifier actually applies to (issue #760, {@link
     * ModifyPageContent#representativeEntry}) with the modifier applied resting on the table over
     * the one-slot plate, the recipe's reagent items cycling in the slot and naming themselves on
     * hover ({@code ElementItem}'s default tooltip).
     */
    private void modifierBlocks(List<Block> blocks, ResourceLocation id) {
        String base = "modifier." + id.getNamespace() + "." + id.getPath();
        titleBlock(blocks, Component.translatable(base + ".name")
                .withStyle(Style.EMPTY.withColor(ForgeweaveModifiers.color(id))));
        bodyBlocks(blocks, Component.translatable(base + ".description"));
        bulletBlocks(blocks, ModifyPageContent.MODIFIER_EFFECTS_TITLE,
                i -> ModifyPageContent.modifierEffectKey(id, i));
        modifierDiagramBlock(blocks, id);
    }

    /**
     * The bullet list both page kinds share -- upstream renders {@code "● "} + line per entry
     * under the underlined header. Keys are collected while they exist, so the port can cover tools
     * and modifiers incrementally without a hole ever rendering as a raw key ({@code
     * BookLangCoverageTest} guards the runs for gaps).
     */
    private void bulletBlocks(List<Block> blocks, String titleKey, IntFunction<String> keyOf) {
        if (!I18n.exists(keyOf.apply(0))) {
            return;
        }
        Component head = Component.translatable(titleKey).withStyle(ChatFormatting.UNDERLINE);
        blocks.add(new Block(this.font.lineHeight + 4, (graphics, x, y) ->
                graphics.drawString(this.font, head, x, y + 2, TITLE_COLOR, false)));
        for (int i = 0; I18n.exists(keyOf.apply(i)); i++) {
            bodyBlocks(blocks, Component.literal("● ").append(Component.translatable(keyOf.apply(i))));
        }
    }

    /**
     * {@code ContentTool#build}'s diagram, one indivisible block: the tabletop, the 72x72 slot ring
     * tinted with the appearance slot colour, the demo tool over an untinted single-slot plate at
     * the centre, and the tool's parts -- each painted with a demo material -- at upstream's five
     * slot offsets, in upstream's exact draw order. No tooltips: upstream sets {@code noTooltip} on
     * every item here.
     */
    private void toolDiagramBlock(List<Block> blocks, ToolAssemblyRecipes.Entry entry) {
        int sx = (PAGE_TEXT_W - ModifyPageContent.SLOTS.w()) / 2;
        int toolDx = sx + (ModifyPageContent.SLOTS.w() - ITEM_SIZE) / 2;
        int toolDy = 28; // ContentTool: table and tool sit at imgY + 28 inside the ring
        ItemStack demo = demoTool(entry);
        List<ItemStack> parts = new ArrayList<>();
        for (int i = 0; i < entry.slotCount(); i++) {
            PartItem part = entry.part(i);
            ItemStack stack = new ItemStack(part);
            stack.set(ForgeweaveDataComponents.MATERIAL.get(), ModifyPageContent.demoMaterial(part.kind(), i));
            parts.add(stack);
        }
        List<ItemStack> partStacks = List.copyOf(parts);
        blocks.add(new Block(toolDy + ModifyPageContent.TABLE.h() + 4, (graphics, x, y) -> {
            spriteBlit(graphics, ModifyPageContent.TABLE,
                    x + sx + (ModifyPageContent.SLOTS.w() - ModifyPageContent.TABLE.w()) / 2, y + toolDy, 0xFFFFFF);
            spriteBlit(graphics, ModifyPageContent.SLOTS, x + sx, y, ModifyPageContent.SLOT_COLOR);
            graphics.renderItem(demo, x + toolDx, y + toolDy);
            spriteBlit(graphics, ModifyPageContent.SLOT_1, x + toolDx - 3, y + toolDy - 3, 0xFFFFFF);
            for (int i = 0; i < partStacks.size() && i < ModifyPageContent.TOOL_SLOT_X.length; i++) {
                graphics.renderItem(partStacks.get(i), x + toolDx + ModifyPageContent.TOOL_SLOT_X[i],
                        y + toolDy + ModifyPageContent.TOOL_SLOT_Y[i]);
            }
        }));
    }

    /**
     * {@code ContentModifier#build}'s diagram, one indivisible block, everything on one centre line: the
     * demo tool in its plate, the table it stands on, then the reagents ({@link
     * ModifyPageContent#MODIFIER_REAGENTS_Y}). What is in the slots is what the recipe viewers show ({@link
     * ModifierLevelCost}), amounts included, one way to pay after another, each in a plate with exactly
     * as many slots as it needs. Under the plate it says whether that is per level or for which level.
     */
    private void modifierDiagramBlock(List<Block> blocks, ResourceLocation id) {
        List<ReagentView> views = modifierReagents(id);
        ItemStack demo = modifierDemoTool(id);
        List<Region> regions = new ArrayList<>();
        for (int count : views.stream().map(view -> view.stacks().size()).distinct().toList()) {
            ModifyPageContent.ReagentPlate plate = ModifyPageContent.reagentPlate(count);
            for (int i = 0; i < Math.min(count, plate.slots().size()); i++) {
                int index = i;
                regions.add(new Region(centred(plate.width()) + plate.slots().get(i)[0],
                        ModifyPageContent.MODIFIER_REAGENTS_Y + plate.slots().get(i)[1], ITEM_SIZE, ITEM_SIZE, NO_TARGET,
                        () -> reagentTooltip(cycled(views).stacks().get(index)),
                        () -> cycled(views).stacks().size() == count));
            }
        }
        int height = views.stream().mapToInt(view -> ModifyPageContent.reagentPlate(view.stacks().size()).height()
                + view.lines().size() * this.font.lineHeight).max().orElse(ModifyPageContent.SLOT_1.h());
        blocks.add(new Block(ModifyPageContent.MODIFIER_REAGENTS_Y + height + 4, (graphics, x, y) -> {
            spriteBlit(graphics, ModifyPageContent.TABLE, x + centred(ModifyPageContent.TABLE.w()),
                    y + ModifyPageContent.MODIFIER_TABLE_Y, 0xFFFFFF);
            int toolX = x + centred(ModifyPageContent.SLOT_1.w());
            spriteBlit(graphics, ModifyPageContent.SLOT_1, toolX, y, 0xFFFFFF);
            graphics.renderItem(demo, toolX + ModifyPageContent.SLOT_INSET, y + ModifyPageContent.SLOT_INSET);
            drawReagents(graphics, views.isEmpty() ? new ReagentView(List.of(), List.of()) : cycled(views), x,
                    y + ModifyPageContent.MODIFIER_REAGENTS_Y);
        }, regions));
    }

    private void drawReagents(GuiGraphics graphics, ReagentView view, int x, int y) {
        ModifyPageContent.ReagentPlate plate = ModifyPageContent.reagentPlate(view.stacks().size());
        int plateX = x + centred(plate.width());
        for (int row = 0; row < plate.rows(); row++) {
            spriteBlit(graphics, plate.sprite(), plateX, y + plate.rowY(row), ModifyPageContent.SLOT_COLOR);
        }
        for (int i = 0; i < Math.min(view.stacks().size(), plate.slots().size()); i++) {
            ItemStack stack = view.stacks().get(i);
            int itemX = plateX + plate.slots().get(i)[0];
            int itemY = y + plate.slots().get(i)[1];
            graphics.renderItem(stack, itemX, itemY);
            graphics.renderItemDecorations(this.font, stack, itemX, itemY,
                    ModifierLevelCost.isShortened(stack) ? ModifierLevelCost.shortCount(stack.getCount()) : null);
        }
        int lineY = y + plate.height() + 2;
        for (Component line : view.lines()) {
            graphics.drawString(this.font, line, x + centred(this.font.width(line)), lineY, TITLE_COLOR, false);
            lineY += this.font.lineHeight;
        }
    }

    /** Where something {@code width} wide starts to sit in the middle of the page. */
    private static int centred(int width) {
        return (PAGE_TEXT_W - width) / 2;
    }

    /** The name of a reagent, and its exact amount when the slot shows a short one. */
    private static List<Component> reagentTooltip(ItemStack stack) {
        List<Component> lines = new ArrayList<>(ModifierLevelCost.exactLine(stack));
        lines.addFirst(stack.getHoverName());
        return lines;
    }

    /** One way to pay for a level: a stack per slot, and what it says under them. */
    private record ReagentView(List<ItemStack> stacks, List<Component> lines) {}

    /** {@code ElementItem}'s cycle: the stack the current frame shows, advancing every 90 draws. */
    private <T> T cycled(List<T> stacks) {
        return stacks.get((this.frame / MaterialPageContent.ITEM_SWITCH_TICKS) % stacks.size());
    }

    /**
     * The tool assembled from {@link ModifyPageContent#demoMaterial}'s roster -- upstream's
     * {@code buildItemForRenderingInGui}. Outside a loaded world (no registries) or for a material
     * missing a slot's stats the plain item stands in, which renders the tool's base art.
     */
    private ItemStack demoTool(ToolAssemblyRecipes.Entry entry) {
        HolderLookup.Provider registries = registries();
        if (registries != null) {
            List<ResourceLocation> materials = new ArrayList<>();
            for (int i = 0; i < entry.slotCount(); i++) {
                materials.add(ModifyPageContent.demoMaterial(entry.part(i).kind(), i));
            }
            Optional<ItemStack> built = ToolAssemblyRecipes.assemble(registries, entry, materials);
            if (built.isPresent()) {
                return built.get();
            }
        }
        return new ItemStack(entry.tool().get());
    }

    /**
     * {@code ContentModifier#getDemoTools}: a demo tool with one level of the modifier applied, so
     * modifier art and glint show on it. Issue #760: upstream's own {@code demoTool} default was
     * always a pickaxe, illustrating every modifier -- including armor-only and projectile-only ones
     * that can never actually take it -- with the wrong picture. Issue #794: {@link
     * ModifyPageContent#representativeEntry} originally trusted a category heuristic alone, which was
     * itself wrong for the width/height expanders and others; it now asks {@link
     * dev.gkissel.forgeweave.modifier.ModifierApplication#acceptsToolShape} -- the Tool Station's own
     * gate -- so the picked entry is compatible by construction.
     */
    private ItemStack modifierDemoTool(ResourceLocation id) {
        Modifier modifier = ForgeweaveModifiers.get(id);
        ToolAssemblyRecipes.Entry entry =
                ModifyPageContent.representativeEntry(registries(), modifier != null ? modifier : new Modifier() {});
        ItemStack demo = demoTool(entry);
        demo.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(id, 1)));
        return demo;
    }

    /**
     * What the modifier's slots cycle through -- upstream {@code IModifierDisplay#getItems}, with every
     * recipe of the modifier and every level that costs something else. Empty outside a loaded world,
     * which leaves the slot empty exactly as upstream leaves a modifier with no display items.
     */
    private List<ReagentView> modifierReagents(ResourceLocation id) {
        HolderLookup.Provider registries = registries();
        if (registries == null) {
            return List.of();
        }
        List<ModifierRecipe> recipes = this.minecraft.level.registryAccess().registryOrThrow(ModifierRecipe.REGISTRY)
                .stream().filter(recipe -> recipe.modifier().equals(id)).toList();
        List<ReagentView> views = new ArrayList<>();
        for (ModifierLevelCost cost : ModifierLevelCost.ofAll(registries, recipes)) {
            for (int way = 0; way < cost.ways(); way++) {
                List<ItemStack> stacks = cost.way(way).stream().filter(stack -> !stack.isEmpty()).toList();
                if (stacks.isEmpty()) {
                    continue;
                }
                views.add(new ReagentView(stacks, cost.levelCap() == 0 ? cost.capLine(stacks.getFirst()) : cost.levelLines()));
            }
        }
        return views;
    }

    /** A tinted region blit from the modify sheet -- {@code ElementImage} with a colour. */
    private static void spriteBlit(GuiGraphics graphics, Sprite sprite, int x, int y, int tint) {
        setColor(graphics, tint);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(TEX_MODIFY, x, y, sprite.u(), sprite.v(), sprite.w(), sprite.h(),
                ModifyPageContent.TEX_SIZE, ModifyPageContent.TEX_SIZE);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /**
     * The generated index page (issue #651): Mantle's {@code ContentSectionList#build} centres a
     * 3x3 grid of {@code ElementSection} buttons on the page -- 42x42 cells five pixels apart, the
     * section's icon item drawn at 2x (32px) in the middle, a hover wash behind it, and, since
     * Tinkers' {@code appearance.json} sets {@code drawSectionListText}, the section title centred
     * under the icon at {@code HEIGHT - lineHeight/2}, half-black until hovered. Clicking jumps to
     * the section's first page; hovering names the section ({@code ElementSection#drawOverlay}).
     * One indivisible block: the whole grid always fits one leaf.
     *
     * <p>Deviation: upstream dims an unhovered icon to 50% alpha; {@code GuiGraphics#renderItem}
     * takes no colour multiplier in 1.21, so only the hover wash and text colours survive -- the
     * same recorded limitation as the material grid's icons.
     */
    private void sectionListBlock(List<Block> blocks, List<BookLink> links, int sectionStartPage) {
        final int cell = BookLayout.INDEX_CELL;
        final int icon = 32;      // ElementSection.IMG_SIZE
        final int pitch = BookLayout.INDEX_COLUMN_W;

        List<Region> regions = new ArrayList<>();
        for (int i = 0; i < links.size(); i++) {
            BookLink link = links.get(i);
            regions.add(Region.of(BookLayout.indexCellX(i), BookLayout.indexCellY(i), cell, cell,
                    sectionStartPage + link.targetPage(), Component.translatable(link.labelKey())));
        }
        List<Region> cells = List.copyOf(regions);
        blocks.add(new Block(BookLayout.indexCellY(links.size() - 1) + cell, (graphics, x, y) -> {
            for (int i = 0; i < cells.size(); i++) {
                Region region = cells.get(i);
                BookLink link = links.get(i);
                int cellX = x + region.dx();
                int cellY = y + region.dy();
                int iconX = cellX + (cell - icon) / 2;
                int iconY = cellY + (cell - icon) / 2;
                boolean over = this.hovered == region;
                if (over) {
                    graphics.fill(iconX, iconY, iconX + icon, iconY + icon, HOVER_COLOR);
                }
                ItemStack stack = link.icon() == null ? ItemStack.EMPTY : link.icon().get();
                graphics.pose().pushPose();
                graphics.pose().translate(iconX, iconY, 0.0F);
                graphics.pose().scale(2.0F, 2.0F, 1.0F);
                graphics.renderItem(stack, 0, 0);
                graphics.pose().popPose();
                if (this.appearance.drawSectionListText()) {
                    // Playtest 1.0.0 line 98: "Introduction" is 62px and ran into "Smeltery", so a
                    // label wider than its column shrinks to fit it, around the same centre.
                    Component label = Component.translatable(link.labelKey());
                    int labelWidth = this.font.width(label);
                    float labelScale = BookLayout.fitScale(labelWidth, pitch, 1.0F);
                    graphics.pose().pushPose();
                    graphics.pose().translate(cellX + cell / 2.0F, cellY + cell - this.font.lineHeight / 2.0F, 0.0F);
                    graphics.pose().scale(labelScale, labelScale, 1.0F);
                    graphics.drawString(this.font, label, -labelWidth / 2, 0,
                            over ? 0xFF000000 : 0x7F000000, false);
                    graphics.pose().popPose();
                }
            }
        }, cells));
    }

    /**
     * Upstream {@code ContentListing#build}: a titled page of {@code "- "}-bulleted rows, each a
     * link to one page of the section, the bullet turning into {@code " > "} and the row into dark
     * red under the cursor ({@code ElementListingLeft#draw}).
     *
     * <p>Deviation: past fourteen rows upstream halves the row width and fills a second column,
     * with no third -- a 31-row listing like Forgeweave's modifiers section would draw its last
     * three rows off the leaf. This engine paginates instead, so a long listing continues onto the
     * next leaf, the same answer issue #428 already gave for every other overlong page.
     */
    private void listingBlocks(List<Block> blocks, String titleKey, List<BookLink> links, int sectionStartPage) {
        titleBlock(blocks, Component.translatable(titleKey));
        for (BookLink link : links) {
            Component label = Component.translatable(link.labelKey());
            Region region = Region.of(0, 0, PAGE_TEXT_W, this.font.lineHeight,
                    sectionStartPage + link.targetPage(), null);
            blocks.add(new Block(this.font.lineHeight + 1, (graphics, x, y) -> {
                boolean over = this.hovered == region;
                String bullet = over ? " > " : "- ";
                graphics.drawString(this.font, bullet, x, y, LINK_COLOR, false);
                graphics.drawString(this.font, label, x + this.font.width(bullet), y,
                        over ? LINK_COLOR : TEXT_COLOR, false);
            }, List.of(region)));
            // Issue #1104: a row may carry a sentence under it -- the materials chapter's stage
            // listing says what unlocks each stage there, since the stage name alone does not.
            if (link.descriptionKey() != null) {
                bodyBlocks(blocks, Component.translatable(link.descriptionKey())
                        .withStyle(ChatFormatting.ITALIC));
            }
        }
    }

    /**
     * Upstream {@code ContentPageIconList#build}: a titled grid of item icons inset 15px from the
     * page edge in 20px cells, filled left to right and wrapped, each icon linking to a page and
     * naming it on hover behind a hover wash ({@code ElementPageIconLink}). With #430's real
     * 182px leaf the row is upstream's own {@code (PAGE_WIDTH - 30) / 20} = 7 columns.
     *
     * <p>Deviations: one grid row is one block, so an overlong grid continues onto the next leaf
     * rather than onto upstream's hand-counted {@code getPagesNeededForItemCount} overview pages,
     * and the cells stay at scale 1 -- which is what upstream's own scale search settles on the
     * moment a grid needs more than one page, as Forgeweave's material roster does. Upstream also
     * dims an unhovered icon to 50% alpha; {@code GuiGraphics#renderItem} takes no colour
     * multiplier in 1.21, so only the hover wash survives.
     */
    private void iconGridBlocks(List<Block> blocks, String titleKey, List<BookLink> links, int sectionStartPage) {
        titleBlock(blocks, Component.translatable(titleKey));
        int columns = Math.max(1, (PAGE_TEXT_W - 2 * GRID_MARGIN) / GRID_CELL);
        for (int first = 0; first < links.size(); first += columns) {
            List<ItemStack> icons = new ArrayList<>();
            List<Region> regions = new ArrayList<>();
            for (BookLink link : links.subList(first, Math.min(first + columns, links.size()))) {
                icons.add(link.icon() == null ? ItemStack.EMPTY : link.icon().get());
                Component name = Component.translatable(link.labelKey());
                regions.add(Region.of(GRID_MARGIN + regions.size() * GRID_CELL, 0, GRID_CELL, GRID_CELL,
                        sectionStartPage + link.targetPage(),
                        link.color() == null ? name : name.copy().withStyle(Style.EMPTY.withColor(link.color()))));
            }
            List<Region> row = List.copyOf(regions);
            List<ItemStack> stacks = List.copyOf(icons);
            blocks.add(new Block(GRID_CELL, (graphics, x, y) -> {
                for (int i = 0; i < row.size(); i++) {
                    int cellX = x + row.get(i).dx();
                    if (this.hovered == row.get(i)) {
                        graphics.fill(cellX, y, cellX + GRID_CELL, y + GRID_CELL, HOVER_COLOR);
                    }
                    graphics.renderItem(stacks.get(i), cellX + 2, y + 2);
                }
            }, row));
        }
    }

    /**
     * Upstream {@code ContentMaterial#build} (issue #633): the material's coloured name, the display
     * bar of the stations and demo tools that use it, one block per stat type it carries -- the
     * parts that read that stat as a cycling icon, the stat type's name underlined beside them, then
     * its hover-explained stat and trait lines -- and the italic flavour quote if the language file
     * has one. {@link MaterialPageContent} decides all of that; this measures and draws it.
     *
     * <p>Deviation: upstream lays the page out absolutely -- the display bar as a vertical column
     * pinned to the outer edge of the leaf, the stat blocks as two columns with EXTRA and the quote
     * on a hand-computed second row. This engine paginates a single column (issue #428), which is
     * what keeps a many-trait material's blocks from running off the leaf, so the bar becomes a row
     * under the title and the blocks stack.
     */
    private void materialBlocks(List<Block> blocks, MaterialPage page) {
        Material material = page.material();
        titleBlock(blocks, Component
                .translatable("material." + page.id().getNamespace() + "." + page.id().getPath())
                .withStyle(Style.EMPTY.withColor(material.color())));

        blocks.add(hoverLineBlock(MaterialPageContent.stageLine(page.stage()), TEXT_COLOR));
        displayBarBlock(blocks, page);
        madeFromBlocks(blocks, page);

        for (StatGroup group : MaterialPageContent.statGroups(material)) {
            int gap = MaterialPageContent.gapAbove(group);
            if (gap > 0) {
                blocks.add(new Block(gap, (graphics, x, y) -> {}));
            }
            statGroupBlocks(blocks, page, group);
        }

        flavourBlocks(blocks, page.id());
    }

    /**
     * How the material is made (issue #1104): the underlined header, then one row per source --
     * an alloy's molten inputs, each linking to the input material's own page so a chain like
     * truesteel can be walked back a step at a time, or the items that melt into it. Nothing at all
     * for a material the Part Builder is the only route to, whose display-bar icon already says so.
     */
    private void madeFromBlocks(List<Block> blocks, MaterialPage page) {
        HolderLookup.Provider registries = registries();
        if (registries == null) {
            return;
        }
        MaterialPageContent.madeFrom(registries, page.id(), page.material()).ifPresent(made -> {
            Component header = Component.translatable(made.headerKey()).withStyle(ChatFormatting.UNDERLINE);
            blocks.add(new Block(this.font.lineHeight + 4, (graphics, x, y) ->
                    graphics.drawString(this.font, header, x, y + 2, TITLE_COLOR, false)));
            for (MaterialPageContent.Source source : made.sources()) {
                blocks.add(sourceRowBlock(source));
            }
        });
    }

    /** One "how it is made" row: the source's icon at half scale, its label, and its link. */
    private Block sourceRowBlock(MaterialPageContent.Source source) {
        int target = source.material() == null ? NO_TARGET
                : this.materialPages.getOrDefault(source.material(), NO_TARGET);
        Region region = Region.of(0, 0, 10 + this.font.width(source.label()), this.font.lineHeight,
                target, null);
        return new Block(this.font.lineHeight + 2, (graphics, x, y) -> {
            graphics.pose().pushPose();
            graphics.pose().translate(x, y, 0.0F);
            graphics.pose().scale(0.5F, 0.5F, 1.0F);
            graphics.renderItem(source.icon(), 0, 0);
            graphics.pose().popPose();
            graphics.drawString(this.font, source.label(), x + 10, y,
                    target == NO_TARGET ? TEXT_COLOR : this.hovered == region ? LINK_COLOR : TEXT_COLOR, false);
        }, List.of(region));
    }

    /**
     * One trait family's reference entry (issue #1104): the family's name, then per level its
     * description and the materials that grant it, each material row linking to its own page. A
     * single-level family draws no level heading, since there is nothing to tell it apart from.
     */
    private void traitBlocks(List<Block> blocks, BookTraits.Family family) {
        titleBlock(blocks, Component.translatable(family.nameKey()).withStyle(ChatFormatting.DARK_GRAY));
        if (family.sameSides()) {
            worksOnBlock(blocks, family.rungs().getFirst());
        }
        for (BookTraits.Rung rung : family.rungs()) {
            if (family.maxLevel() > 1) {
                blocks.add(lineBlock(MaterialPageContent.traitLevel(rung.level()), TITLE_COLOR));
            }
            if (!family.sameSides()) {
                worksOnBlock(blocks, rung);
            }
            bodyBlocks(blocks, MaterialPageContent.traitDescription(rung.id()));
            Component header = Component.translatable(MaterialPageContent.TRAIT_GRANTED_BY)
                    .withStyle(ChatFormatting.UNDERLINE);
            blocks.add(new Block(this.font.lineHeight + 4, (graphics, x, y) ->
                    graphics.drawString(this.font, header, x, y + 2, TITLE_COLOR, false)));
            for (ResourceLocation material : rung.materials()) {
                blocks.add(materialRowBlock(material));
            }
        }
    }

    /** The line saying whether a trait works on tools, armor or both (issue #1592). */
    private void worksOnBlock(List<Block> blocks, BookTraits.Rung rung) {
        BookTraits.worksOnKey(rung.sides()).ifPresent(key -> bodyBlocks(blocks,
                Component.translatable(key).withStyle(ChatFormatting.ITALIC)));
    }

    /** One material row of a trait entry: a listing row that jumps to that material's page. */
    private Block materialRowBlock(ResourceLocation material) {
        Component label = Component.translatable(
                "material." + material.getNamespace() + "." + material.getPath());
        int target = this.materialPages.getOrDefault(material, NO_TARGET);
        Region region = Region.of(0, 0, PAGE_TEXT_W, this.font.lineHeight, target, null);
        return new Block(this.font.lineHeight + 1, (graphics, x, y) -> {
            boolean over = this.hovered == region;
            String bullet = over ? " > " : "- ";
            graphics.drawString(this.font, bullet, x, y, LINK_COLOR, false);
            graphics.drawString(this.font, label, x + this.font.width(bullet), y,
                    over ? LINK_COLOR : TEXT_COLOR, false);
        }, List.of(region));
    }

    /**
     * Upstream {@code ContentMaterial#addDisplayItems}: the representative item, the stations that
     * turn the material into parts, then demo tools built wholly out of it, capped at nine icons in
     * total and each naming itself on hover.
     */
    private void displayBarBlock(List<Block> blocks, MaterialPage page) {
        List<Icon> icons = new ArrayList<>(MaterialPageContent.craftIcons(page.id(), page.material()));
        HolderLookup.Provider registries = registries();
        if (registries != null) {
            for (ToolAssemblyRecipes.Entry entry :
                    MaterialPageContent.demoTools(page.material(), MaterialPageContent.DISPLAY_ITEMS - icons.size())) {
                ToolAssemblyRecipes.assemble(registries, entry, Collections.nCopies(entry.slotCount(), page.id()))
                        .ifPresent(tool -> icons.add(new Icon(tool, null)));
            }
        }
        if (icons.isEmpty()) {
            return;
        }

        List<Icon> bar = List.copyOf(icons.subList(0, Math.min(icons.size(), MaterialPageContent.DISPLAY_ITEMS)));
        List<Region> regions = new ArrayList<>();
        for (int i = 0; i < bar.size(); i++) {
            Icon icon = bar.get(i);
            regions.add(Region.of(i * ITEM_SIZE, 0, ITEM_SIZE, ITEM_SIZE, NO_TARGET,
                    icon.tooltip() == null ? icon.stack().getHoverName() : icon.tooltip()));
        }
        blocks.add(new Block(ITEM_SIZE + 4, (graphics, x, y) -> {
            for (int i = 0; i < bar.size(); i++) {
                graphics.renderItem(bar.get(i).stack(), x + i * ITEM_SIZE, y);
            }
        }, List.copyOf(regions)));
    }

    /**
     * Upstream {@code ContentMaterial#addStatsDisplay}: the parts that have a use for the stat drawn
     * at half scale, the stat type's own name underlined beside them, then the block's stat lines
     * and the traits a part of that kind grants -- every one of which explains itself on hover.
     */
    private void statGroupBlocks(List<Block> blocks, MaterialPage page, StatGroup group) {
        List<ItemStack> parts = MaterialPageContent.partsFor(group, page.id());
        Component name = Component.translatable(group.nameKey()).withStyle(ChatFormatting.UNDERLINE);
        List<Block> lines = new ArrayList<>();
        lines.add(group.plating().isEmpty()
                ? new Block(this.font.lineHeight + 4, (graphics, x, y) -> statHeading(graphics, parts, name, x, y + 1))
                : platingTableBlock(parts, name, group, page.id()));
        for (Component stat : group.stats()) {
            lines.add(hoverLineBlock(stat, TEXT_COLOR));
        }
        for (MaterialPageContent.TraitLine trait : group.traits()) {
            // Issue #1104: the line still explains itself on hover, and now also jumps to the
            // trait's reference entry, which is where its other levels and the other materials that
            // grant it are.
            lines.add(hoverLineBlock(trait.line(), TEXT_COLOR, traitTarget(trait.id())));
        }
        if (group.plating().isEmpty()) {
            blocks.addAll(lines);
        } else {
            blocks.add(together(lines));
        }
    }

    /** One block out of several, for lines that only make sense next to each other: they turn the page together. */
    private static Block together(List<Block> parts) {
        List<Region> regions = new ArrayList<>();
        int height = 0;
        for (Block part : parts) {
            for (Region region : part.regions()) {
                regions.add(new Region(region.dx(), height + region.dy(), region.w(), region.h(), region.targetPage(),
                        region.tooltip()));
            }
            height += part.height();
        }
        List<Block> stacked = List.copyOf(parts);
        return new Block(height, (graphics, x, y) -> {
            int partY = y;
            for (Block part : stacked) {
                part.drawer().draw(graphics, x, partY);
                partY += part.height();
            }
        }, List.copyOf(regions));
    }

    /** A stat block's heading: the parts that read the stat, cycling at half scale, and its name. */
    private void statHeading(GuiGraphics graphics, List<ItemStack> parts, Component name, int x, int y) {
        if (!parts.isEmpty()) {
            graphics.pose().pushPose();
            graphics.pose().translate(x, y, 0.0F);
            graphics.pose().scale(0.5F, 0.5F, 1.0F);
            graphics.renderItem(cycled(parts), 0, 0);
            graphics.pose().popPose();
        }
        graphics.drawString(this.font, name, x + 10, y, TITLE_COLOR, false);
    }

    /**
     * The four plating pieces as a table (issue #1597), one block: the block's heading with the pieces'
     * icons right of it, then a row for durability and one for armor. A column's hover has the piece's
     * name and all four of its numbers.
     */
    private Block platingTableBlock(List<ItemStack> parts, Component heading, StatGroup group,
            ResourceLocation material) {
        List<MaterialPageContent.PlatingPiece> pieces = group.plating();
        int labels = 10 + this.font.width(heading);
        for (int row = 0; row < MaterialPageContent.PLATING_ROWS; row++) {
            labels = Math.max(labels, this.font.width(pieces.getFirst().label(row)));
        }
        int firstColumn = labels + 4;
        int pitch = (PAGE_TEXT_W - firstColumn) / pieces.size();
        int rowsY = ITEM_SIZE + 2;
        int height = rowsY + MaterialPageContent.PLATING_ROWS * (this.font.lineHeight + 1);
        List<Region> regions = new ArrayList<>();
        for (MaterialPageContent.PlatingPiece piece : pieces) {
            piece.part().set(ForgeweaveDataComponents.MATERIAL.get(), material);
            regions.add(Region.lines(firstColumn + regions.size() * pitch, 0, pitch, height - 1, NO_TARGET, piece.tooltip()));
        }
        return new Block(height, (graphics, x, y) -> {
            statHeading(graphics, parts, heading, x, y + 5);
            for (int row = 0; row < MaterialPageContent.PLATING_ROWS; row++) {
                graphics.drawString(this.font, pieces.getFirst().label(row), x,
                        y + rowsY + row * (this.font.lineHeight + 1), TEXT_COLOR, false);
            }
            for (int i = 0; i < pieces.size(); i++) {
                int columnX = x + firstColumn + i * pitch;
                graphics.renderItem(pieces.get(i).part(), columnX, y);
                for (int row = 0; row < MaterialPageContent.PLATING_ROWS; row++) {
                    graphics.drawString(this.font, pieces.get(i).value(row), columnX,
                            y + rowsY + row * (this.font.lineHeight + 1), TEXT_COLOR, false);
                }
            }
        }, List.copyOf(regions));
    }

    /**
     * Upstream's inspirational quote: {@code "<material>.flavour"} in italics, wrapped in quotation
     * marks, and nothing at all when the language file defines no such string -- which upstream's own
     * book does for every material but wood and stone.
     */
    private void flavourBlocks(List<Block> blocks, ResourceLocation id) {
        String key = MaterialPageContent.flavourKey(id);
        if (!I18n.exists(key)) {
            return;
        }
        bodyBlocks(blocks, Component.literal("\"").append(Component.translatable(key)).append("\"")
                .withStyle(ChatFormatting.ITALIC));
    }

    /** The registries a demo tool is assembled against, or {@code null} outside a loaded world. */
    @Nullable
    private HolderLookup.Provider registries() {
        return this.minecraft == null || this.minecraft.level == null
                ? null : this.minecraft.level.registryAccess();
    }

    /**
     * A whole centred title is one block: it wraps, but it never splits across leaves. An empty one is
     * upstream's way to say that a page goes on from the one before, and takes no room. A color too
     * pale for the paper is darkened ({@link BookGeometry#titleColor}).
     */
    private void titleBlock(List<Block> blocks, Component title) {
        if (title.getString().isEmpty()) {
            return;
        }
        TextColor color = title.getStyle().getColor();
        List<FormattedCharSequence> lines = this.font.split(color == null ? title : title.copy()
                .withStyle(style -> style.withColor(BookGeometry.titleColor(color.getValue()))), PAGE_TEXT_W);
        blocks.add(new Block(lines.size() * this.font.lineHeight + 5, (graphics, x, y) -> {
            int cursor = y;
            for (FormattedCharSequence line : lines) {
                graphics.drawString(this.font, line, x + (PAGE_TEXT_W - this.font.width(line)) / 2, cursor,
                        TITLE_COLOR, false);
                cursor += this.font.lineHeight;
            }
        }));
    }

    /** One block per wrapped line, so body text continues onto the next leaf a line at a time. */
    private void bodyBlocks(List<Block> blocks, Component text) {
        for (FormattedCharSequence line : this.font.split(text, PAGE_TEXT_W)) {
            blocks.add(new Block(this.font.lineHeight + 1,
                    (graphics, x, y) -> graphics.drawString(this.font, line, x, y, TEXT_COLOR, false)));
        }
    }

    private Block lineBlock(Component line, int color) {
        return new Block(this.font.lineHeight + 1,
                (graphics, x, y) -> graphics.drawString(this.font, line, x, y, color, false));
    }

    /**
     * A body line that explains itself on hover, which is what upstream's material page gives every
     * stat line ({@code IMaterialStats#getLocalizedDesc}) and every trait line. The hover area is
     * the drawn text, not the whole leaf width, exactly as a {@code TextData} tooltip's is.
     */
    private Block hoverLineBlock(Component line, int color) {
        return hoverLineBlock(line, color, NO_TARGET);
    }

    /** As above, and a jump to {@code targetPage} when the line is also a cross-reference (#1104). */
    private Block hoverLineBlock(Component line, int color, int targetPage) {
        Component tooltip = line.getStyle().getHoverEvent() == null ? null
                : line.getStyle().getHoverEvent().getValue(HoverEvent.Action.SHOW_TEXT);
        Block block = lineBlock(line, color);
        return tooltip == null && targetPage == NO_TARGET ? block
                : new Block(block.height(), block.drawer(), List.of(Region.of(
                        0, 0, this.font.width(line), this.font.lineHeight, targetPage, tooltip)));
    }

    private boolean hasPrev() {
        return this.spread >= 0; // upstream: visible on every spread; from the first it re-closes the cover
    }

    private boolean hasNext() {
        return this.spread < lastSpread();
    }

    private boolean hasBack() {
        return this.spread >= 0 && this.history.canReturn(this.spread);
    }

    private boolean overBackArrow(double mouseX, double mouseY) {
        return hasBack() && over(mouseX, mouseY, BookGeometry.backArrowX(this.width),
                BookGeometry.backArrowY(this.height), BookGeometry.ARROW_W, BookGeometry.ARROW_H);
    }

    private boolean hasIndexArrow() {
        // Upstream GuiBook#updateScreen: visible once the shown pages are past the index section.
        // With more than nine sections the index runs over several spreads, and those stay arrowless
        // (the previous arrow walks back through them).
        int indexPages = this.sections.get(0).pages().size();
        return this.spread >= 0 && (pastIndex(BookGeometry.leftSlot(this.spread), indexPages)
                || pastIndex(BookGeometry.rightSlot(this.spread), indexPages));
    }

    private boolean pastIndex(int slot, int indexPages) {
        return slot >= 0 && slot < this.slotPage.length && this.slotPage[slot] >= indexPages;
    }

    private boolean over(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    /** A page turn. Unlike upstream's {@code actionPerformed}, it does not retire the returner arrow (#1251). */
    private void turnTo(int spread) {
        this.spread = spread;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            boolean cover = this.spread < 0;
            if (hasNext() && over(mouseX, mouseY, BookGeometry.nextArrowX(this.width, cover),
                    BookGeometry.arrowY(this.height), BookGeometry.ARROW_W, BookGeometry.ARROW_H)) {
                turnTo(this.spread + 1);
                return true;
            }
            if (!cover) {
                if (hasPrev() && over(mouseX, mouseY, BookGeometry.prevArrowX(this.width),
                        BookGeometry.arrowY(this.height), BookGeometry.ARROW_W, BookGeometry.ARROW_H)) {
                    turnTo(this.spread - 1);
                    return true;
                }
                if (overBackArrow(mouseX, mouseY)) {
                    turnTo(this.history.back(this.spread));
                    return true;
                }
                if (hasIndexArrow() && over(mouseX, mouseY, BookGeometry.indexArrowX(this.width),
                        BookGeometry.indexArrowY(this.height), BookGeometry.ARROW_INDEX_SIZE,
                        BookGeometry.ARROW_INDEX_SIZE)) {
                    goToPageReturning(0);
                    return true;
                }
                Region region = regionAt(mouseX, mouseY);
                if (region != null) {
                    // The structure page's clicks (issue #651): the refresh arrow toggles the
                    // build-up animation (ElementStructure.onButtonClick BUTTON_ID_ANIMATE), and
                    // pressing anywhere else on the element starts the rotation drag
                    // (ElementStructure.mouseClicked's lastClick).
                    StructureElement toggled = this.structureToggles.get(region);
                    if (toggled != null) {
                        toggled.toggleAnimation();
                        return true;
                    }
                    StructureElement dragged = this.structureBodies.get(region);
                    if (dragged != null) {
                        dragged.beginDrag(mouseX, mouseY);
                        this.draggedStructure = dragged;
                        return true;
                    }
                    if (region.targetPage() >= 0) {
                        goToPageReturning(BookGeometry.spreadOf(this.pageFirstSlot[region.targetPage()]));
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** Upstream {@code ElementStructure#mouseReleased}: letting go of the button ends the drag. */
    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.draggedStructure != null) {
            this.draggedStructure.endDrag();
            this.draggedStructure = null;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    /**
     * Upstream's {@code go-to-page-rtn}: the jump every index row, listing row and grid icon makes,
     * which remembers where it came from so the returner arrow can undo it. The index arrow jumps
     * this way too.
     */
    private void goToPageReturning(int spread) {
        this.history.jump(this.spread, spread);
        this.spread = spread;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // Upstream binds A/D alongside the arrow keys (GuiBook.keyTyped).
        if ((keyCode == GLFW.GLFW_KEY_RIGHT || keyCode == GLFW.GLFW_KEY_D) && hasNext()) {
            turnTo(this.spread + 1);
            return true;
        }
        if ((keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_A) && hasPrev()) {
            turnTo(this.spread - 1);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** Upstream turns pages on the wheel: scroll down is next, scroll up is previous. */
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY < 0 && hasNext()) {
            turnTo(this.spread + 1);
            return true;
        }
        if (scrollY > 0 && hasPrev()) {
            turnTo(this.spread - 1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
