package dev.gkissel.forgeweave.client.tierspread;

import static dev.gkissel.forgeweave.block.SmelteryCore.DEEP;
import static dev.gkissel.forgeweave.block.SmelteryCore.END;
import static dev.gkissel.forgeweave.block.SmelteryCore.NETHER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;

class RepaintsTest {
    private final Repaints repaints = new Repaints();

    @Test
    void twoSmelteriesThatShareABrickAreShownOnce() {
        assertFalse(repaints.undone(BlockPos.ZERO, NETHER, END, 1000));
        for (int i = 1; i < 50; i += 2) {
            assertTrue(repaints.undone(BlockPos.ZERO, END, NETHER, 1000 + i * 20));
            assertTrue(repaints.undone(BlockPos.ZERO, NETHER, END, 1020 + i * 20));
        }
    }

    @Test
    void aNewCoreIsShownEvenIfItBringsTheOldTierBack() {
        repaints.corePlaced(1000);
        assertFalse(repaints.undone(BlockPos.ZERO, NETHER, END, 1010));
        repaints.corePlaced(1040);
        assertFalse(repaints.undone(BlockPos.ZERO, END, NETHER, 1060));
    }

    @Test
    void aThirdTierIsAlwaysShown() {
        assertFalse(repaints.undone(BlockPos.ZERO, NETHER, END, 1000));
        assertFalse(repaints.undone(BlockPos.ZERO, END, DEEP, 1020));
    }

    @Test
    void aBrickThatWentBackLongAfterIsShown() {
        assertFalse(repaints.undone(BlockPos.ZERO, NETHER, END, 1000));
        assertFalse(repaints.undone(BlockPos.ZERO, END, NETHER, 1001 + Repaints.SOON));
    }

    @Test
    void itRemembersOnlySoManyBricks() {
        for (int i = 0; i < Repaints.MOST * 2; i++) {
            repaints.undone(new BlockPos(i, 0, 0), NETHER, END, 1000);
        }
        assertEquals(Repaints.MOST, repaints.size());
    }
}
