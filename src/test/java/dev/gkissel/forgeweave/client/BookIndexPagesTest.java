package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import dev.gkissel.forgeweave.client.book.BookContent;
import dev.gkissel.forgeweave.client.book.BookLayout;
import dev.gkissel.forgeweave.client.book.BookPage;
import dev.gkissel.forgeweave.client.book.BookSection;

/**
 * The section index past nine sections. Mantle's {@code BookTransformer.IndexTranformer} makes one
 * 3x3 {@code ContentSectionList} page per nine sections, so a 23-section book gets three index
 * pages (9, 9 and 5 buttons), each button still on the page and clear of its neighbours, and
 * every section after the index still opening on a left leaf.
 */
class BookIndexPagesTest {

    /** Font#lineHeight in 1.21; the index label is one line drawn half below its button. */
    private static final int LINE_HEIGHT = 9;

    private static final int SECTIONS = 23;

    /** Sections of {@code i % 4 + 1} pages each; the icon is never drawn here, so it is never called. */
    private static List<BookSection> fakeSections() {
        return IntStream.range(0, SECTIONS)
                .mapToObj(i -> new BookSection("section" + i, () -> null,
                        IntStream.range(0, i % 4 + 1)
                                .<BookPage>mapToObj(p -> new BookPage.TextPage("t" + i + "." + p, "x"))
                                .toList()))
                .toList();
    }

    @Test
    void twentyThreeSectionsSpreadOverThreeIndexPagesInOrder() {
        List<BookSection> sections = fakeSections();
        BookSection index = BookContent.indexSection(sections);

        assertEquals(3, index.pages().size());
        int expectedTarget = index.pages().size();
        int section = 0;
        for (int p = 0; p < index.pages().size(); p++) {
            BookPage.SectionListPage page = assertInstanceOf(BookPage.SectionListPage.class, index.pages().get(p));
            assertEquals("page" + (p + 1), page.name());
            assertEquals(p < 2 ? 9 : 5, page.links().size());
            for (var link : page.links()) {
                assertEquals("section" + section, link.labelKey());
                assertEquals(expectedTarget, link.targetPage(), "button for section" + section);
                expectedTarget += sections.get(section).pages().size();
                section++;
            }
        }
        assertEquals(SECTIONS, section);
    }

    @Test
    void everyIndexButtonAndLabelFitsItsPageWithoutOverlap() {
        int cell = BookLayout.INDEX_CELL;
        int labelHalfW = BookLayout.INDEX_COLUMN_W / 2; // labels shrink to the column (fitScale)
        List<int[]> boxes = new ArrayList<>();
        for (int i = 0; i < BookLayout.INDEX_PAGE_SECTIONS; i++) {
            int x = BookLayout.indexCellX(i);
            int y = BookLayout.indexCellY(i);
            int centre = x + cell / 2;
            int labelBottom = y + cell - LINE_HEIGHT / 2 + LINE_HEIGHT;
            assertTrue(x >= 0 && x + cell <= BookLayout.PAGE_TEXT_W, "button " + i + " x " + x);
            assertTrue(centre - labelHalfW >= 0 && centre + labelHalfW <= BookLayout.PAGE_TEXT_W,
                    "label " + i + " runs off the page sideways");
            assertTrue(y >= 0 && labelBottom <= BookLayout.PAGE_TEXT_H,
                    "button " + i + " or its label runs into the page number row: " + labelBottom);
            boxes.add(new int[] {x, y, x + cell, y + cell});
        }
        for (int a = 0; a < boxes.size(); a++) {
            for (int b = a + 1; b < boxes.size(); b++) {
                int[] p = boxes.get(a);
                int[] q = boxes.get(b);
                boolean overlap = p[0] < q[2] && q[0] < p[2] && p[1] < q[3] && q[1] < p[3];
                assertFalse(overlap, "buttons " + a + " and " + b + " overlap");
            }
        }
    }

    @Test
    void theIndexFillsTheFirstLeavesAndEverySectionStillStartsOnALeftLeaf() {
        List<BookSection> sections = new ArrayList<>(fakeSections());
        sections.add(0, BookContent.indexSection(sections));

        List<List<Integer>> pages = new ArrayList<>();
        List<Integer> starts = new ArrayList<>();
        for (BookSection s : sections) {
            starts.add(pages.size());
            s.pages().forEach(page -> pages.add(List.of(BookLayout.PAGE_TEXT_H))); // one full leaf each
        }
        List<BookLayout.Slot> slots = BookLayout.padToLeftLeaves(
                BookLayout.paginate(pages, BookLayout.PAGE_TEXT_H), starts);

        for (int p = 0; p < 3; p++) {
            assertEquals(p, BookLayout.firstSlotOf(slots, p), "index page" + (p + 1) + " leaf");
        }
        for (int s = 1; s < sections.size(); s++) {
            int slot = BookLayout.firstSlotOf(slots, starts.get(s));
            assertEquals(1, slot % 2, "section" + (s - 1) + " must open on a left leaf, got slot " + slot);
        }
    }
}
