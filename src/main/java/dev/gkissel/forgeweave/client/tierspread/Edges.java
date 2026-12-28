package dev.gkissel.forgeweave.client.tierspread;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Which cells of which faces touch each point on the edges of the blocks that are changing, so that the metal
 * finds its way from one face to the next. A face has to {@link #leave} once its block is done: while two
 * changes overlap this never empties by itself.
 */
final class Edges<F> {
    record Cell<F>(F face, int cell) {}

    private final Map<Long, List<Cell<F>>> cells = new HashMap<>();
    private final Map<F, List<Long>> points = new IdentityHashMap<>();

    void add(long point, F face, int cell) {
        cells.computeIfAbsent(point, key -> new ArrayList<>(2)).add(new Cell<>(face, cell));
        points.computeIfAbsent(face, key -> new ArrayList<>()).add(point);
    }

    List<Cell<F>> at(long point) {
        return cells.getOrDefault(point, List.of());
    }

    void leave(F face) {
        List<Long> touched = points.remove(face);
        if (touched == null) {
            return;
        }
        for (long point : touched) {
            cells.computeIfPresent(point, (key, met) -> {
                met.removeIf(cell -> cell.face == face);
                return met.isEmpty() ? null : met;
            });
        }
    }

    void clear() {
        cells.clear();
        points.clear();
    }

    boolean isEmpty() {
        return cells.isEmpty() && points.isEmpty();
    }
}
