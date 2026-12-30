package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.gkissel.forgeweave.client.book.BookLayout;
import dev.gkissel.forgeweave.client.book.BookLayout.Slot;
import dev.gkissel.forgeweave.client.book.ModifyPageContent;

/**
 * Issue #428: guide book pages drew straight past the bottom of the parchment, over the page number
 * and off the leaf, because {@code BookScreen} only word-wrapped to the page width and advanced its
 * cursor with no bound at all. {@link BookLayout} is the fix's pure half -- it splits a page that
 * does not fit onto continuation slots, 1.12-style -- so the guarantee "nothing is ever laid out
 * below the page body" is checkable here, with no client.
 */
class BookPaginationTest {

    private static final int LINE = 10; // the vanilla font's 9px line plus BookScreen's 1px lead
    private static final int TITLE = 14; // one wrapped title line plus its 5px gap

    private static List<Integer> blocks(int count, int height) {
        return Collections.nCopies(count, height);
    }

    @Test
    void aPageThatFitsStaysOnOneSlot() {
        List<Slot> slots = BookLayout.paginate(List.of(blocks(6, 10)), BookLayout.PAGE_TEXT_H);

        assertEquals(List.of(new Slot(0, 0, 6)), slots);
    }

    @Test
    void aPageTallerThanTheLeafSpillsOntoContinuationSlots() {
        // 40 lines of 10px against a 164px body: 16 fit, so 40 lines need three slots.
        List<Slot> slots = BookLayout.paginate(List.of(blocks(40, LINE)), BookLayout.PAGE_TEXT_H);

        assertEquals(3, slots.size(), "40 body lines should need ceil(40 / 16) slots, got " + slots);
        assertEquals(0, slots.get(0).firstBlock());
        assertEquals(40, slots.stream().mapToInt(Slot::blockCount).sum(), "no block may be dropped");
        assertTrue(slots.stream().allMatch(slot -> slot.page() == 0));
    }

    @Test
    void onlyTheFirstSlotOfAPageCarriesItsTitle() {
        // Block 0 is the title (BookScreen lays a page's title, image and tool icon out first).
        List<Integer> page = new ArrayList<>();
        page.add(TITLE);
        page.addAll(blocks(30, LINE));

        List<Slot> slots = BookLayout.paginate(List.of(page), BookLayout.PAGE_TEXT_H);

        assertTrue(slots.size() > 1, "the page should have split, got " + slots);
        assertEquals(0, slots.get(0).firstBlock(), "the title belongs on the first slot");
        assertTrue(slots.get(1).firstBlock() > 0, "a continuation slot must not repeat the title");
    }

    @Test
    void noSlotIsEverLaidOutBelowThePageBody() {
        List<List<Integer>> pages = List.of(
                blocks(1, 9),
                blocks(40, LINE),
                blocks(17, LINE),
                List.of(TITLE, 70, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10),
                blocks(200, 3));

        List<Slot> slots = BookLayout.paginate(pages, BookLayout.PAGE_TEXT_H);

        for (Slot slot : slots) {
            int height = pages.get(slot.page())
                    .subList(slot.firstBlock(), slot.firstBlock() + slot.blockCount())
                    .stream().mapToInt(Integer::intValue).sum();
            assertTrue(height <= BookLayout.PAGE_TEXT_H,
                    "slot " + slot + " lays out " + height + "px into a " + BookLayout.PAGE_TEXT_H + "px page");
        }
    }

    /** The hard lower bound: an unsplittable block never loops forever and is never dropped. */
    @Test
    void aBlockTallerThanTheLeafStillGetsASlotOfItsOwn() {
        List<Slot> slots = BookLayout.paginate(List.of(List.of(400, LINE)), BookLayout.PAGE_TEXT_H);

        assertEquals(2, slots.size(), "the oversized block should not share a slot, got " + slots);
        assertEquals(new Slot(0, 0, 1), slots.get(0));
        assertEquals(new Slot(0, 1, 1), slots.get(1));
    }

    @Test
    void indexReferencesPointAtTheFirstSlotOfTheirPage() {
        List<List<Integer>> pages = List.of(blocks(40, LINE), blocks(2, LINE), blocks(40, LINE));

        List<Slot> slots = BookLayout.paginate(pages, BookLayout.PAGE_TEXT_H);

        assertEquals(0, BookLayout.firstSlotOf(slots, 0));
        assertEquals(3, BookLayout.firstSlotOf(slots, 1), "page 1 sits after page 0's three slots");
        assertEquals(4, BookLayout.firstSlotOf(slots, 2));
        for (int page = 0; page < pages.size(); page++) {
            assertEquals(0, slots.get(BookLayout.firstSlotOf(slots, page)).firstBlock(),
                    "an index row must land on the start of the page, not mid-way through it");
        }
    }

    /**
     * Issue #651, the padding transformer: slot 0 (the index leaf) sits alone on the right leaf of
     * the first spread and slots 2s-1/2s share spread s, so a slot is a left leaf iff its index is
     * odd. Padding inserts empty filler leaves so every section after the first starts on a left
     * leaf -- the later-Mantle padding transformer's guarantee, applied at slot level because
     * Forgeweave paginates its generated pages (#428) rather than hand-splitting them.
     */
    @Test
    void sectionsStartOnLeftLeavesAfterPadding() {
        // Four one-section pages; page 2 spills over two slots, pushing page 3 onto an even slot.
        List<List<Integer>> pages = List.of(
                blocks(2, LINE), blocks(2, LINE), blocks(30, LINE), blocks(2, LINE));
        List<Slot> laid = BookLayout.paginate(pages, BookLayout.PAGE_TEXT_H);

        List<Slot> padded = BookLayout.padToLeftLeaves(laid, List.of(0, 1, 2, 3));

        assertEquals(0, BookLayout.firstSlotOf(padded, 0), "the index leaf stays on the right leaf");
        for (int page = 1; page < pages.size(); page++) {
            assertEquals(1, BookLayout.firstSlotOf(padded, page) % 2,
                    "section page " + page + " must start on a left (odd) slot, got " + padded);
        }
        assertEquals(laid.size() + 1, padded.size(), "exactly one filler needed here: " + padded);
        assertEquals(BookLayout.FILLER, padded.get(2), "the filler sits before page 2's first slot");
    }

    /** A section already starting on a left leaf gets no filler, and nothing precedes the first page. */
    @Test
    void paddingInsertsNothingWhereSectionsAlreadyStartLeft() {
        List<List<Integer>> pages = List.of(blocks(2, LINE), blocks(2, LINE), blocks(2, LINE));
        List<Slot> laid = BookLayout.paginate(pages, BookLayout.PAGE_TEXT_H);

        // Sections at 0 (slot 0, right leaf of the first spread) and 1 (slot 1, already left).
        assertEquals(laid, BookLayout.padToLeftLeaves(laid, List.of(0, 1)));
    }

    /** A continuation slot mid-page is never a section start, so padding never splits a page. */
    @Test
    void paddingNeverSeparatesAPageFromItsContinuation() {
        List<List<Integer>> pages = List.of(blocks(2, LINE), blocks(30, LINE));
        List<Slot> laid = BookLayout.paginate(pages, BookLayout.PAGE_TEXT_H);

        List<Slot> padded = BookLayout.padToLeftLeaves(laid, List.of(0, 1));

        List<Slot> pageOneSlots = padded.stream().filter(slot -> slot.page() == 1).toList();
        assertEquals(2, pageOneSlots.size());
        int first = padded.indexOf(pageOneSlots.get(0));
        assertEquals(pageOneSlots.get(1), padded.get(first + 1),
                "page 1's continuation must follow it immediately: " + padded);
    }

    /** A material with a long trait list -- the registry-driven page kind that grows without notice. */
    @Test
    void aMaterialPageWithTwelveTraitsSplits() {
        List<Integer> page = new ArrayList<>();
        page.add(TITLE);
        page.addAll(blocks(7, LINE)); // head, handle, extra, bow and bowstring stat rows
        page.add(4 + 9 + 2); // the traits header and its gap
        page.addAll(blocks(12, LINE));

        List<Slot> slots = BookLayout.paginate(List.of(page), BookLayout.PAGE_TEXT_H);

        assertTrue(page.stream().mapToInt(Integer::intValue).sum() > BookLayout.PAGE_TEXT_H,
                "non-vacuity: a 12-trait material page must be taller than a leaf to be worth testing");
        assertTrue(slots.size() > 1, "a 12-trait material page should paginate, got " + slots);
    }

    /**
     * Issue #750: {@code BookScreen#toolBlocks} used to lay a tool page out as title, description,
     * properties, then the modify-station diagram last. A tool with enough description/properties
     * text to fill a leaf pushed the diagram alone onto the next leaf -- the facing page of the
     * spread -- so the entry read as an unrelated description page and image page. The diagram now
     * sits right behind the title, so the pair can never land on different leaves no matter how long
     * the description or properties list runs; only the text tail ever spills onto a continuation
     * leaf, still following the diagram it belongs to.
     */
    @Test
    void theToolDiagramNeverSeparatesFromItsTitle() {
        int diagramHeight = 28 + ModifyPageContent.TABLE.h() + 4; // BookScreen#toolDiagramBlock
        List<Integer> page = new ArrayList<>();
        page.add(TITLE);
        page.add(diagramHeight);
        page.addAll(blocks(40, LINE)); // an arbitrarily long description + properties tail

        List<Slot> slots = BookLayout.paginate(List.of(page), BookLayout.PAGE_TEXT_H);

        assertTrue(page.stream().mapToInt(Integer::intValue).sum() > BookLayout.PAGE_TEXT_H,
                "non-vacuity: this page must be taller than a leaf to be worth testing");
        Slot first = slots.get(0);
        assertEquals(0, first.firstBlock());
        assertTrue(first.blockCount() >= 2,
                "the title and the diagram must share the first leaf, got " + slots);
    }

    /** A page of two leaves that would start on the right one is moved, so both can be seen at once. */
    @Test
    void aLongPageCanBeKeptOnOneSpread() {
        List<Slot> laid = BookLayout.paginate(List.of(List.of(10), List.of(10), List.of(60, 60)), 100);
        assertEquals(Set.of(2), BookLayout.longPages(laid));

        List<Slot> padded = BookLayout.padToLeftLeaves(laid, BookLayout.longPages(laid));

        int first = BookLayout.firstSlotOf(padded, 2);
        assertEquals(1, first % 2, "odd slots are left leaves");
        assertEquals(2, padded.get(first + 1).page(), "the second leaf faces the first");
    }
}
