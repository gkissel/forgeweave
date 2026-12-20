package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.gkissel.forgeweave.client.book.BookHistory;

/** The guide book's way back after a jump (issue #1251). */
class BookHistoryTest {

    private final BookHistory history = new BookHistory();

    @Test
    void aFreshBookHasNowhereToReturnTo() {
        assertFalse(history.canReturn(0));
        assertEquals(7, history.back(7));
    }

    @Test
    void returnsToTheListAfterPagingPastTheLinkedPage() {
        history.jump(4, 20);
        // The reader then pages 20 -> 23, which the history never hears about.
        assertTrue(history.canReturn(23));
        assertEquals(4, history.back(23));
        assertFalse(history.canReturn(4));
    }

    @Test
    void nestedJumpsUnwindNewestFirst() {
        history.jump(0, 4);
        history.jump(4, 20);
        history.jump(22, 50);
        assertEquals(22, history.back(50));
        assertEquals(4, history.back(22));
        assertEquals(0, history.back(4));
        assertFalse(history.canReturn(0));
    }

    @Test
    void aJumpToTheSpreadAlreadyShownIsNotRecorded() {
        history.jump(4, 4);
        assertFalse(history.canReturn(9));
    }

    @Test
    void theArrowHidesOnTheOnlySpreadItWouldReturnTo() {
        history.jump(4, 5);
        assertFalse(history.canReturn(4), "paged back by hand: the arrow would do nothing");
        assertTrue(history.canReturn(6), "paging on brings it back");
    }

    @Test
    void goingBackSkipsTheSpreadAlreadyShown() {
        history.jump(0, 4);
        history.jump(4, 20);
        assertEquals(0, history.back(4));
    }

    @Test
    void leavingTheSameSpreadTwiceInARowIsOneEntry() {
        history.jump(4, 20);
        history.jump(4, 30);
        assertEquals(4, history.back(30));
        assertFalse(history.canReturn(30));
    }

    @Test
    void aShorterLayoutPullsEntriesInsideTheBook() {
        history.jump(3, 40);
        history.jump(40, 45);
        history.jump(45, 2);
        history.clamp(30);
        assertEquals(30, history.back(2));
        assertEquals(3, history.back(30), "40 and 45 both clamp to 30 and must not need two clicks");
    }

    @Test
    void aSameSizedLayoutKeepsEveryEntry() {
        history.jump(3, 40);
        history.jump(40, 2);
        history.clamp(45);
        assertEquals(40, history.back(2));
        assertEquals(3, history.back(40));
    }

    @Test
    void theOldestJumpsFallOffPastTheLimit() {
        for (int i = 0; i <= BookHistory.MAX_ENTRIES; i++) {
            history.jump(i, i + 1);
        }
        int current = BookHistory.MAX_ENTRIES + 1;
        for (int i = BookHistory.MAX_ENTRIES; i >= 1; i--) {
            assertTrue(history.canReturn(current));
            current = history.back(current);
            assertEquals(i, current);
        }
        assertFalse(history.canReturn(current), "spread 0 was the oldest entry");
    }
}
