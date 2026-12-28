package dev.gkissel.forgeweave.block;

import java.util.Locale;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.common.extensions.IBlockExtension;

/**
 * How a client hears that a smeltery's block takes a new tier. {@link SearedTier} swaps the block states one
 * by one along the {@link GooPath}; a client that sees such a swap puts goo on the block while it changes
 * ({@code client.tierspread.GooCreep}). Nothing extra is sent, and a client that draws nothing already shows
 * the right block.
 */
public final class TierSpread {
    /** The last candidates. {@code -Dforgeweave.tier_spread=goo_blocks|mortar|mortar_goo|mortar_forge} picks one; only the chosen one stays. */
    public enum Candidate {
        /** Goo from block to block. */
        GOO_BLOCKS,
        /** The new mortar runs through the joints, then the bricks change. */
        MORTAR,
        /** The same, but goo comes out of the joints and covers each brick while it changes. */
        MORTAR_GOO,
        /** The mortar is molten metal, and its heat recasts each brick: they glow from the joints inward and cool again. */
        MORTAR_FORGE
    }

    public static volatile Candidate current = Candidate.valueOf(System.getProperty("forgeweave.tier_spread", "mortar").toUpperCase(Locale.ROOT));

    /** Set by the client. Does nothing on a dedicated server. */
    public static volatile Listener listener = (level, pos, before, after) -> {};

    private TierSpread() {}

    /** Hears that the block at {@code pos} went from {@code before} to {@code after}, another tier of the same block. */
    @FunctionalInterface
    public interface Listener {
        void repainted(Level level, BlockPos pos, BlockState before, BlockState after);
    }

    /** A block that wears a tier. It tells the client's {@link #listener} when that tier changes. */
    public interface Wearer extends IBlockExtension {
        @Override
        default void onBlockStateChange(LevelReader reader, BlockPos pos, BlockState before, BlockState after) {
            if (reader instanceof Level level && level.isClientSide && before.is(after.getBlock())
                    && SearedTier.needsPaint(before, SearedTier.tierOf(after))) {
                listener.repainted(level, pos.immutable(), before, after);
            }
        }
    }
}
