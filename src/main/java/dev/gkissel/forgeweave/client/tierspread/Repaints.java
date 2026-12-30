package dev.gkissel.forgeweave.client.tierspread;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.core.BlockPos;

import dev.gkissel.forgeweave.block.SmelteryCore;

/**
 * Tells a new core from two smelteries that quarrel over a brick. On a server that runs Forgeweave 1.3.4 or older,
 * two formed smelteries of different tiers that share a wall each paint it back on every scan, for ever. That is no
 * change worth showing.
 */
final class Repaints {
    /** Ticks a brick counts as just painted, and a core as just placed: longer than a scan and the longest spread. */
    static final int SOON = 200;
    static final int MOST = 4096;

    private record Was(SmelteryCore tier, long at) {}

    private final Map<BlockPos, Was> last = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<BlockPos, Was> eldest) {
            return size() > MOST;
        }
    };
    private boolean placed;
    private long placedAt;

    void corePlaced(long now) {
        placed = true;
        placedAt = now;
    }

    /** Notes that a brick went from one tier to another. @return whether it only went back, with no new core behind it */
    boolean undone(BlockPos pos, SmelteryCore before, SmelteryCore after, long now) {
        Was was = last.remove(pos);
        last.put(pos, new Was(before, now));
        return was != null && was.tier == after && now - was.at <= SOON && !(placed && now - placedAt <= SOON);
    }

    void clear() {
        last.clear();
        placed = false;
    }

    int size() {
        return last.size();
    }
}
