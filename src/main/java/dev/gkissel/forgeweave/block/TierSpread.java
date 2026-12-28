package dev.gkissel.forgeweave.block;

import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.common.extensions.IBlockExtension;

/**
 * How a client hears that a smeltery's block takes a new tier. {@link SearedTier} swaps the block states one
 * by one along the {@link TierPath}; a client that sees such a swap draws the change over it
 * ({@code client.tierspread.MortarFlow}). Nothing extra is sent, and a client that draws nothing already shows
 * the right block.
 */
public final class TierSpread {
    /** Set by the client. Does nothing on a dedicated server. */
    public static volatile Listener listener = (level, pos, before, after) -> {};

    /** Set by the client too: hears that a core was placed in this level, so a new tier may follow. */
    public static volatile Consumer<Level> coreListener = level -> {};

    private TierSpread() {}

    /** What a core block passes on from {@link IBlockExtension#onBlockStateChange}. */
    static void coreChanged(LevelReader reader, BlockState before, BlockState after) {
        if (reader instanceof Level level && level.isClientSide() && !before.is(after.getBlock())) {
            coreListener.accept(level);
        }
    }

    /** Hears that the block at {@code pos} went from {@code before} to {@code after}, another tier of the same block. */
    @FunctionalInterface
    public interface Listener {
        void repainted(Level level, BlockPos pos, BlockState before, BlockState after);
    }

    /** A block that wears a tier. It tells the client's {@link #listener} when that tier changes. */
    public interface Wearer extends IBlockExtension {
        @Override
        default void onBlockStateChange(LevelReader reader, BlockPos pos, BlockState before, BlockState after) {
            if (reader instanceof Level level && level.isClientSide() && before.is(after.getBlock())
                    && SearedTier.needsPaint(before, SearedTier.tierOf(after))) {
                listener.repainted(level, pos.immutable(), before, after);
            }
        }
    }
}
