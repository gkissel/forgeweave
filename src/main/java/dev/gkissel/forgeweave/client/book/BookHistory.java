package dev.gkissel.forgeweave.client.book;

import java.util.ArrayList;
import java.util.List;

/**
 * The spreads the reader jumped away from, newest last: what the returner arrow walks back through
 * (issue #1251). A link or the index arrow records the spread it left; turning pages records nothing
 * and forgets nothing, so the arrow still leads back to the list after paging past the linked page.
 *
 * <p>Holds no client types, so a plain JUnit test covers it.
 */
public final class BookHistory {

    /** Past this many jumps the oldest is forgotten. */
    public static final int MAX_ENTRIES = 64;

    private final List<Integer> spreads = new ArrayList<>();

    /** Records a jump. One that lands on the spread already shown goes nowhere, so it leaves no entry. */
    public void jump(int from, int to) {
        if (from == to) {
            return;
        }
        push(from);
        if (this.spreads.size() > MAX_ENTRIES) {
            this.spreads.removeFirst();
        }
    }

    /**
     * Whether going back would move the reader. False with an empty history, and also when paging
     * has already brought them to the only spread left in it: an arrow there would do nothing.
     */
    public boolean canReturn(int current) {
        return this.spreads.stream().anyMatch(spread -> spread != current);
    }

    /**
     * Takes back the latest jump and returns the spread it left, skipping entries for the spread
     * already shown. Returns {@code current} when there is nowhere to go.
     */
    public int back(int current) {
        while (!this.spreads.isEmpty()) {
            int spread = this.spreads.removeLast();
            if (spread != current) {
                return spread;
            }
        }
        return current;
    }

    /** Pulls every entry inside a book that now ends at {@code lastSpread}, after a fresh layout. */
    public void clamp(int lastSpread) {
        List<Integer> old = List.copyOf(this.spreads);
        this.spreads.clear();
        old.forEach(spread -> push(Math.min(spread, lastSpread)));
    }

    private void push(int spread) {
        if (this.spreads.isEmpty() || this.spreads.getLast() != spread) {
            this.spreads.add(spread);
        }
    }
}
