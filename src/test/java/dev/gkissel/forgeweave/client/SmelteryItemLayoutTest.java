package dev.gkissel.forgeweave.client;

import static dev.gkissel.forgeweave.client.SmelteryControllerBlockEntityRenderer.slotX;
import static dev.gkissel.forgeweave.client.SmelteryControllerBlockEntityRenderer.slotY;
import static dev.gkissel.forgeweave.client.SmelteryControllerBlockEntityRenderer.slotZ;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * Where each melting slot is drawn inside the smeltery: upstream {@code SmelteryRenderer}'s
 * {@code h = i / layer; x = i % layer % xd; z = i % layer / xd}.
 */
class SmelteryItemLayoutTest {

    @Test
    void slotsFillXThenZThenGoUpALayer() {
        // A 3 wide, 2 deep interior: a layer holds 6 slots.
        assertEquals(0, slotX(0, 3, 2));
        assertEquals(0, slotZ(0, 3, 2));
        assertEquals(0, slotY(0, 3, 2));

        assertEquals(2, slotX(2, 3, 2));
        assertEquals(0, slotZ(2, 3, 2));

        assertEquals(0, slotX(3, 3, 2));
        assertEquals(1, slotZ(3, 3, 2));
        assertEquals(0, slotY(3, 3, 2));

        assertEquals(0, slotX(6, 3, 2));
        assertEquals(0, slotZ(6, 3, 2));
        assertEquals(1, slotY(6, 3, 2));

        assertEquals(2, slotX(11, 3, 2));
        assertEquals(1, slotZ(11, 3, 2));
        assertEquals(1, slotY(11, 3, 2));
    }

    @Test
    void everyInteriorSlotGetsItsOwnBlock() {
        int width = 4, depth = 3, height = 5;
        Set<Long> seen = new HashSet<>();
        for (int slot = 0; slot < width * depth * height; slot++) {
            int x = slotX(slot, width, depth), y = slotY(slot, width, depth), z = slotZ(slot, width, depth);
            assertTrue(x >= 0 && x < width && y >= 0 && y < height && z >= 0 && z < depth, "slot " + slot);
            assertTrue(seen.add(((long) x << 32) | (y << 16) | z), "slot " + slot + " reuses a block");
        }
    }
}
