package dev.gkissel.forgeweave.client.tierspread;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class EdgesTest {
    @Test
    void aFaceThatLeavesIsLetGoWhileItsNeighbourStays() {
        Edges<Object> edges = new Edges<>();
        Object done = new Object();
        Object changing = new Object();
        edges.add(1L, done, 3);
        edges.add(1L, changing, 5);
        edges.add(2L, done, 4);
        edges.leave(done);
        assertEquals(List.of(new Edges.Cell<>(changing, 5)), edges.at(1L));
        assertTrue(edges.at(2L).isEmpty());
        assertFalse(edges.isEmpty());
        edges.leave(changing);
        assertTrue(edges.isEmpty());
    }

    /** Two smelteries that share a wall can keep changing it, so there is always one block still at it. */
    @Test
    void changesThatOverlapForEverDoNotPileUp() {
        Edges<Object> edges = new Edges<>();
        Object last = new Object();
        edges.add(0L, last, 0);
        for (int i = 0; i < 1000; i++) {
            Object next = new Object();
            edges.add(0L, next, 0);
            edges.leave(last);
            assertEquals(1, edges.at(0L).size());
            last = next;
        }
    }
}
