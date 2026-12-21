package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

/** Saving a plan under a taken name keeps both bookmarks (issue #1341). */
class PlannerBookmarkNameTest {

    @Test
    void aFreeNameIsKept() {
        assertEquals("Iron Broadsword", PlannerBookmarks.uniqueName("Iron Broadsword", List.of("Iron Pickaxe")));
    }

    @Test
    void aTakenNameGetsTheFirstFreeNumber() {
        assertEquals("Iron Broadsword (2)", PlannerBookmarks.uniqueName("Iron Broadsword", List.of("Iron Broadsword")));
        assertEquals("Iron Broadsword (4)", PlannerBookmarks.uniqueName("Iron Broadsword",
                List.of("Iron Broadsword", "Iron Broadsword (2)", "Iron Broadsword (3)")));
    }

    @Test
    void aLongNameIsCutToFitTheNameBox() {
        String full = "A name as long as the box takes!";
        assertEquals(PlannerBookmarks.NAME_MAX_LENGTH, full.length());
        String unique = PlannerBookmarks.uniqueName(full, List.of(full));
        assertEquals("A name as long as the box ta (2)", unique);
        assertEquals(PlannerBookmarks.NAME_MAX_LENGTH, unique.length());
    }
}
