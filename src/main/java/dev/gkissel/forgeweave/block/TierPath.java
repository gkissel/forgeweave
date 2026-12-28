package dev.gkissel.forgeweave.block;

import java.util.ArrayDeque;
import java.util.function.ToIntFunction;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * When each block of a smeltery takes a new tier: out of the core and from each block to the ones it touches.
 * What a player sees is slower and drawn by each client ({@link TierSpread}), so this only has to stay ahead
 * of the metal it draws.
 */
final class TierPath {
    /** Ticks from one block to the next, and at most for a whole smeltery. */
    private static final float PER_BLOCK = 2.5F;
    private static final float LONGEST = 100.0F;

    private TierPath() {}

    /** When the change reaches each block of the walls and floor, in ticks from now. */
    static ToIntFunction<BlockPos> from(BlockPos core, SmelteryStructure structure) {
        Long2IntMap steps = new Long2IntOpenHashMap();
        ArrayDeque<BlockPos> next = new ArrayDeque<>();
        steps.put(core.asLong(), 0);
        next.add(core);
        int last = 1;
        while (!next.isEmpty()) {
            BlockPos here = next.poll();
            last = Math.max(last, steps.get(here.asLong()));
            for (Direction way : Direction.values()) {
                BlockPos beside = here.relative(way);
                // The shell has no lid: containsShell counts a course above the walls that is not there.
                if (beside.getY() <= structure.interiorMax().getY() && structure.containsShell(beside) && !steps.containsKey(beside.asLong())) {
                    steps.put(beside.asLong(), steps.get(here.asLong()) + 1);
                    next.add(beside);
                }
            }
        }
        float pace = Math.min(PER_BLOCK, LONGEST / last);
        return pos -> 1 + Math.round(steps.get(pos.asLong()) * pace);
    }
}
