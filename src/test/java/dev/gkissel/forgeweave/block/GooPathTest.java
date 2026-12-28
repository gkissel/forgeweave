package dev.gkissel.forgeweave.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

/** The goo has to reach every block, out of the core, over blocks that touch, and in a time a player will watch. */
class GooPathTest {
    private static final BlockPos CORE = new BlockPos(100, 64, -40);

    private static Map<BlockPos, Integer> walk(int width, int depth, int height, long seed) {
        SmelteryStructure structure = new SmelteryStructure(CORE.offset(-(width / 2), 0, -depth), CORE.offset(width / 2, height - 1, -1));
        ToIntFunction<BlockPos> path = GooPath.from(CORE, structure, RandomSource.create(seed));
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
        for (long seed = 0; seed < 20; seed++) {
            Map<BlockPos, Integer> reached = walk(7, 5, 3, seed);
            for (Map.Entry<BlockPos, Integer> block : reached.entrySet()) {
                if (block.getKey().equals(CORE)) {
                    continue;
                }
                assertTrue(block.getValue() > 1, () -> block.getKey() + " was never reached");
                boolean touched = false;
                for (Direction way : Direction.values()) {
                    Integer beside = reached.get(block.getKey().relative(way));
                    touched |= beside != null && beside <= block.getValue();
                }
                assertTrue(touched, () -> "nothing beside " + block.getKey() + " had goo before it did");
            }
        }
    }

    @Test
    void aSmelteryOfAnySizeIsDoneInEightSeconds() {
        assertTrue(last(walk(1, 1, 1, 1)) >= 40, "the smallest should still be seen to change");
        assertTrue(last(walk(9, 9, 200, 1)) <= 161, "the largest takes too long");
    }

    /** An even wave would reach all blocks of one distance together. */
    @Test
    void theGooIsUneven() {
        Map<BlockPos, Integer> reached = walk(9, 9, 5, 3);
        Set<Integer> times = new HashSet<>();
        for (BlockPos pos : reached.keySet()) {
            if (pos.distManhattan(CORE) == 5) {
                times.add(reached.get(pos));
            }
        }
        int spread = times.stream().mapToInt(i -> i).max().orElseThrow() - times.stream().mapToInt(i -> i).min().orElseThrow();
        assertTrue(spread >= 15, "blocks 5 away from the core all changed within " + spread + " ticks");
        assertEquals(walk(9, 9, 5, 3), reached, "the same dice give the same way");
    }

    private static int last(Map<BlockPos, Integer> reached) {
        return reached.values().stream().mapToInt(i -> i).max().orElseThrow();
    }
}
