package dev.gkissel.forgeweave.client.book;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The guide book's page-to-slot layout: how much of a page fits on one rendered leaf, and where the
 * remainder continues. Deliberately free of every {@code net.minecraft} type so it can be unit
 * tested without a client ({@code BookPaginationTest}); {@link BookScreen} owns the measuring (it
 * needs a {@code Font}) and the drawing, this owns only the arithmetic.
 *
 * <p>Upstream 1.12 never scrolls or resizes a page: its book art is fixed and long content is split
 * across pages by hand in {@code book/en_us/**.json} -- {@code intro/welcome.json} runs on into
 * {@code intro/welcome2.json}, whose {@code "title"} is deliberately {@code ""} because a
 * continuation page carries no title (pinned commit c01173c, MIT). Forgeweave's pages are built
 * from lang keys and live registries rather than hand-split JSON, so the same split happens here
 * automatically at layout time instead (issue #428).
 */
public final class BookLayout {

    /** Body width of one page, in pixels: upstream's full page area (issue #430). */
    public static final int PAGE_TEXT_W = BookGeometry.PAGE_WIDTH;

    /**
     * Body height of one page, in pixels. Nothing may ever be drawn below it (issue #428):
     * upstream's page area minus the room its page number row occupies.
     */
    public static final int PAGE_TEXT_H = BookGeometry.PAGE_HEIGHT - BookGeometry.PAGE_NUMBER_CLEARANCE;

    /** One index button: Mantle's {@code ElementSection.WIDTH == HEIGHT}. */
    public static final int INDEX_CELL = 42;

    /** One index column: a button plus the 5px gap to the next, the most room a label has. */
    public static final int INDEX_COLUMN_W = INDEX_CELL + 5;

    /**
     * Section buttons per index page: Mantle's {@code ContentSectionList#addSection} refuses a
     * tenth, and {@code BookTransformer.IndexTranformer} makes {@code ceil(sections / 9)} index
     * pages, so a book with more sections gets more index pages rather than a bigger grid.
     */
    public static final int INDEX_PAGE_SECTIONS = 9;

    /** Index grid columns (and rows): {@code ContentSectionList#build}'s 3x3. */
    public static final int INDEX_COLUMNS = 3;

    /** Index grid side, {@code (ElementSection.WIDTH + 5) * 3 - 5}. */
    public static final int INDEX_GRID_SIDE = INDEX_COLUMN_W * INDEX_COLUMNS - 5;

    /**
     * Where button {@code i} of an index page sits, page-relative: {@code ContentSectionList#build}
     * centres the whole 3x3 grid on the page area (even when the last page is not full) and fills
     * it row by row.
     */
    public static int indexCellX(int i) {
        return (PAGE_TEXT_W - INDEX_GRID_SIDE) / 2 + (i % INDEX_COLUMNS) * INDEX_COLUMN_W;
    }

    /** As {@link #indexCellX}, the row. */
    public static int indexCellY(int i) {
        return (BookGeometry.PAGE_HEIGHT - INDEX_GRID_SIDE) / 2 + (i / INDEX_COLUMNS) * INDEX_COLUMN_W;
    }

    /** Upstream's subtitle scale, kept whenever the subtitle fits. */
    public static final float COVER_SUBTITLE_SCALE = 1.5F;

    /**
     * How wide the cover subtitle may draw, in pixels. It is centred 7px (scaled) right of the
     * screen centre and shares its row with the cover's next arrow at +80px, so 146px keeps its
     * right end left of the arrow at any scale up to 1x. Upstream's subtitle was eight characters,
     * so 1.5x never had to fit anything longer; Forgeweave's runs to 265px at that scale, off the
     * 206px cover (playtest 1.0.0 line 98).
     */
    public static final int COVER_SUBTITLE_W = 146;

    private BookLayout() {
    }

    /**
     * The scale to draw a line of text at: {@code preferred}, or smaller when the line would
     * otherwise run past {@code maxWidth} pixels.
     */
    public static float fitScale(int textWidth, int maxWidth, float preferred) {
        return textWidth * preferred <= maxWidth ? preferred : (float) maxWidth / textWidth;
    }

    /**
     * One rendered leaf of the book: the blocks {@code [firstBlock, firstBlock + blockCount)} of
     * source page {@code page}. A page whose blocks all fit produces exactly one slot; a longer one
     * produces a first slot plus continuation slots, and since a page's title/image/icon are its
     * leading blocks, only the first slot ever shows them.
     */
    public record Slot(int page, int firstBlock, int blockCount) {}

    /**
     * Fills slots greedily, in reading order.
     *
     * @param pages    for each source page, the pixel height of each of its drawable blocks in
     *                 order; a block is the smallest unit that must not be split (one wrapped text
     *                 line, a whole title, an image, a tool icon)
     * @param capacity the body height of one slot, in pixels
     * @return every slot needed to render every page with nothing drawn past {@code capacity}
     */
    public static List<Slot> paginate(List<? extends List<Integer>> pages, int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("a page slot needs a positive height, got " + capacity);
        }
        List<Slot> slots = new ArrayList<>();
        for (int page = 0; page < pages.size(); page++) {
            List<Integer> blocks = pages.get(page);
            int first = 0;
            int used = 0;
            for (int i = 0; i < blocks.size(); i++) {
                // The hard lower bound: a block taller than a whole leaf (an oversized image, a
                // wrapped title with nothing under it) still takes a slot of its own rather than
                // being dropped or looping forever -- it is the one case that can still overhang,
                // and BookScreen scissors the page rect so even that stays inside the parchment.
                if (i > first && used + blocks.get(i) > capacity) {
                    slots.add(new Slot(page, first, i - first));
                    first = i;
                    used = 0;
                }
                used += blocks.get(i);
            }
            slots.add(new Slot(page, first, blocks.size() - first));
        }
        return List.copyOf(slots);
    }

    /** The pages that {@link #paginate} gave more than one leaf. */
    public static Set<Integer> longPages(List<Slot> slots) {
        Set<Integer> pages = new HashSet<>();
        for (Slot slot : slots) {
            if (slot.firstBlock() > 0) {
                pages.add(slot.page());
            }
        }
        return pages;
    }

    /** An empty filler leaf {@link #padToLeftLeaves} inserts; it renders no source page at all. */
    public static final Slot FILLER = new Slot(-1, 0, 0);

    /**
     * The padding transformer (issue #651): slot 0 sits alone on the right leaf of the first
     * spread and slots {@code 2s-1}/{@code 2s} share spread {@code s}, so a slot is a left leaf
     * iff its index is odd. This inserts {@link #FILLER} leaves so that every section after the
     * first starts on a left leaf -- upstream pads at page level (a blank page onto every
     * odd-paged section); Forgeweave's pages split across slots at layout time (#428), so the
     * same guarantee has to be enforced after pagination instead.
     *
     * @param slots             {@link #paginate}'s output
     * @param sectionFirstPages the page index each section starts at, and any other page that has to
     *                          start on a left leaf; the lowest one is the
     *                          book's first page and is never padded (upstream's index leaf also
     *                          opens on the right leaf of the first spread)
     */
    public static List<Slot> padToLeftLeaves(List<Slot> slots, Collection<Integer> sectionFirstPages) {
        Set<Integer> starts = new HashSet<>(sectionFirstPages);
        List<Slot> padded = new ArrayList<>();
        for (Slot slot : slots) {
            boolean sectionStart = slot.firstBlock() == 0 && starts.contains(slot.page());
            if (sectionStart && !padded.isEmpty() && padded.size() % 2 == 0) {
                padded.add(FILLER);
            }
            padded.add(slot);
        }
        return List.copyOf(padded);
    }

    /**
     * The slot a page starts on -- what an index row has to jump to, since a section's first page
     * may now sit several slots further in than its position in the page list suggests.
     */
    public static int firstSlotOf(List<Slot> slots, int page) {
        for (int i = 0; i < slots.size(); i++) {
            if (slots.get(i).page() == page) {
                return i;
            }
        }
        throw new IllegalArgumentException("no slot renders page " + page);
    }
}
