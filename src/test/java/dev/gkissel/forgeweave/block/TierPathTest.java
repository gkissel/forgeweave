package dev.gkissel.forgeweave.block;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.function.ToIntFunction;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** The change has to reach every block, out of the core, over blocks that touch, and ahead of what clients draw. */
class TierPathTest {
    private static final BlockPos CORE = new BlockPos(100, 64, -40);

    private static Map<BlockPos, Integer> walk(int width, int depth, int height) {
        SmelteryStructure structure = new SmelteryStructure(CORE.offset(-(width / 2), 0, -depth), CORE.offset(width / 2, height - 1, -1));
        ToIntFunction<BlockPos> path = TierPath.from(CORE, structure);
        Map<BlockPos, Integer> reached = new HashMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(structure.interiorMin().offset(-1, -1, -1), structure.interiorMax().offset(1, 0, 1))) {
            if (!structure.containsInterior(pos)) {
                reached.put(pos.immutable(), path.applyAsInt(pos));
            }
        }
        return reached;
    }

    @Test
    void everyBlockIsReachedFromOneItTouches() {
        Map<BlockPos, Integer> reached = walk(7, 5, 3);
        for (Map.Entry<BlockPos, Integer> block : reached.entrySet()) {
            if (block.getKey().equals(CORE)) {
                continue;
            }
            assertTrue(block.getValue() > 1, () -> block.getKey() + " was never reached");
            boolean touched = false;
            for (Direction way : Direction.values()) {
                Integer beside = reached.get(block.getKey().relative(way));
                touched |= beside != null && beside < block.getValue();
            }
            assertTrue(touched, () -> "nothing beside " + block.getKey() + " changed before it did");
        }
    }

    @Test
    void aSmelteryOfAnySizeHasChangedInFiveSeconds() {
        assertTrue(last(walk(1, 1, 1)) <= 20, "the smallest takes too long");
        assertTrue(last(walk(9, 9, 200)) <= 101, "the largest takes too long");
    }

    private static int last(Map<BlockPos, Integer> reached) {
        return reached.values().stream().mapToInt(i -> i).max().orElseThrow();
    }
}
