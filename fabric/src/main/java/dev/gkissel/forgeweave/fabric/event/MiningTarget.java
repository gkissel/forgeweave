package dev.gkissel.forgeweave.fabric.event;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;

/** Put on {@code Player} by a mixin. */
public interface MiningTarget {
    /** Notes which block the next questions about mining speed are for, and returns the one noted before. */
    @Nullable
    BlockPos forgeweave$mine(@Nullable BlockPos pos);
}
