package dev.gkissel.forgeweave.block;

import java.util.List;
import java.util.Set;
import java.util.LinkedHashSet;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * The Casters that went to sleep for want of something from their multiblock. Not saved: a Caster looks
 * again when its chunk loads.
 */
public final class CasterWaiters {
    private final Set<BlockPos> waiting = new LinkedHashSet<>();

    void add(BlockPos pos) {
        waiting.add(pos.immutable());
    }

    /** Has every waiting Caster look again. One that still lacks what it needs signs up anew. */
    void wake(@Nullable Level level) {
        if (level == null || level.isClientSide() || waiting.isEmpty()) {
            return;
        }
        List<BlockPos> woken = List.copyOf(waiting);
        waiting.clear();
        for (BlockPos pos : woken) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof SearedCasterBlockEntity caster) {
                caster.wake();
            }
        }
    }
}
