package dev.gkissel.forgeweave.block;

import java.util.PriorityQueue;
import java.util.function.ToIntFunction;

import it.unimi.dsi.fastutil.longs.Long2FloatMap;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

/**
 * The way goo takes over a smeltery ({@link SearedTier}): out of the core and from each block to
 * the ones it touches. Every block holds it up for a different time, so it runs ahead in some places, lags in
 * others and closes in on what it left behind from several sides. A block that keeps a look of its own is
 * crossed but not taken.
 */
final class GooPath {
    /** Ticks for a hold of 1, about what a block costs, and the least and most the goo takes for a whole smeltery. */
    private static final float PER_HOLD = 13.0F;
    private static final float SHORTEST = 40.0F;
    private static final float LONGEST = 160.0F;
    /** How long the quickest block holds it up and how much longer the slowest does. */
    private static final float QUICK = 0.25F;
    private static final float SLOW = 2.0F;

    private record Step(long pos, float at) {}

    /** The mortar finds its own way on the client, so the server only has to stay ahead of it: ticks to a block, and at most. */
    private static final float MORTAR_PER_BLOCK = 2.5F;
    private static final float MORTAR_LONGEST = 100.0F;

    private GooPath() {}

    /** When the goo reaches each block of the walls and floor, in ticks from now. */
    static ToIntFunction<BlockPos> from(BlockPos core, SmelteryStructure structure, RandomSource random) {
        boolean mortar = TierSpread.current != TierSpread.Candidate.GOO_BLOCKS;
        Long2FloatMap reached = new Long2FloatOpenHashMap();
        reached.defaultReturnValue(-1.0F);
        PriorityQueue<Step> next = new PriorityQueue<>((a, b) -> Float.compare(a.at, b.at));
        next.add(new Step(core.asLong(), 0.0F));
        BlockPos.MutableBlockPos beside = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos here = new BlockPos.MutableBlockPos();
        float last = 1.0F;
        while (!next.isEmpty()) {
            Step step = next.poll();
            if (reached.containsKey(step.pos)) {
                continue;
            }
            reached.put(step.pos, step.at);
            last = step.at;
            here.set(step.pos);
            for (Direction way : Direction.values()) {
                beside.setWithOffset(here, way);
                // The shell has no lid: containsShell counts a course above the walls that is not there.
                if (beside.getY() <= structure.interiorMax().getY() && structure.containsShell(beside) && !reached.containsKey(beside.asLong())) {
                    float hold = random.nextFloat();
                    next.add(new Step(beside.asLong(), step.at + (mortar ? 1.0F : QUICK + SLOW * hold * hold)));
                }
            }
        }
        float whole = mortar ? Math.min(MORTAR_PER_BLOCK * last, MORTAR_LONGEST) : Math.clamp(PER_HOLD * last, SHORTEST, LONGEST);
        float pace = whole / Math.max(1.0F, last);
        return pos -> 1 + Math.round(Math.max(0.0F, reached.get(pos.asLong())) * pace);
    }
}
