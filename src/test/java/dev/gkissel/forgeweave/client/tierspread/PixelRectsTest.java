package dev.gkissel.forgeweave.client.tierspread;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Random;

import org.junit.jupiter.api.Test;

/** A changing face is drawn as rectangles; together they have to be exactly the pixels that were asked for. */
class PixelRectsTest {
    private static final int CELLS = PixelRects.SIZE * PixelRects.SIZE;

    @Test
    void rectanglesCoverEveryCellOnceAndNothingElse() {
        Random random = new Random(1635);
        for (int round = 0; round < 200; round++) {
            int[] cells = new int[CELLS];
            for (int i = 0; i < CELLS; i++) {
                cells[i] = random.nextInt(4);
            }
            int[] wanted = cells.clone();
            int[] drawn = new int[CELLS];
            PixelRects.consume(cells, (a0, b0, a1, b1, value) -> {
                for (int b = b0; b < b1; b++) {
                    for (int a = a0; a < a1; a++) {
                        assertEquals(0, drawn[b * PixelRects.SIZE + a], "drawn twice");
                        drawn[b * PixelRects.SIZE + a] = value;
                    }
                }
            });
            assertArrayEquals(wanted, drawn);
            assertArrayEquals(new int[CELLS], cells, "the array has to come back empty");
        }
    }

    @Test
    void aPlainFaceIsOneRectangle() {
        int[] cells = new int[CELLS];
        Arrays.fill(cells, 7);
        int[] count = new int[1];
        PixelRects.consume(cells, (a0, b0, a1, b1, value) -> count[0]++);
        assertEquals(1, count[0]);
    }
}
