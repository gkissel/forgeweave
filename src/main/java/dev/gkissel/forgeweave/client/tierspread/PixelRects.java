package dev.gkissel.forgeweave.client.tierspread;

import java.util.Arrays;

/**
 * Turns a 16x16 picture of a block face into as few rectangles as a simple sweep finds, so that a face
 * with half its pixels gone costs a dozen quads and not 128. Cells are whatever int the caller likes;
 * neighbours with the same value join, and 0 is left out.
 */
final class PixelRects {
    static final int SIZE = 16;

    /** Receives one rectangle, {@code a1} and {@code b1} exclusive. */
    interface Sink {
        void rect(int a0, int b0, int a1, int b1, int value);
    }

    private PixelRects() {}

    /** Reads {@code cells[b * 16 + a]} and clears what it has used: the array is all zero afterwards. */
    static void consume(int[] cells, Sink sink) {
        for (int b = 0; b < SIZE; b++) {
            for (int a = 0; a < SIZE; a++) {
                int value = cells[b * SIZE + a];
                if (value == 0) {
                    continue;
                }
                int a1 = a + 1;
                while (a1 < SIZE && cells[b * SIZE + a1] == value) {
                    a1++;
                }
                int b1 = b + 1;
                while (b1 < SIZE && rowIs(cells, b1, a, a1, value)) {
                    b1++;
                }
                for (int row = b; row < b1; row++) {
                    Arrays.fill(cells, row * SIZE + a, row * SIZE + a1, 0);
                }
                sink.rect(a, b, a1, b1, value);
                a = a1 - 1;
            }
        }
    }

    private static boolean rowIs(int[] cells, int b, int a0, int a1, int value) {
        for (int a = a0; a < a1; a++) {
            if (cells[b * SIZE + a] != value) {
                return false;
            }
        }
        return true;
    }
}
