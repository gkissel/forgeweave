package dev.gkissel.forgeweave.fabric.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/** The same as {@link IItemExtension} for blocks. {@code BlockMixin} holds what a plain block answers. */
public interface IBlockExtension {
    /** The colour, opaque ARGB, this block gives a beacon beam that passes through it, or null for none. */
    @Nullable
    default Integer getBeaconColorMultiplier(BlockState state, LevelReader level, BlockPos pos, BlockPos beaconPos) {
        throw added();
    }

    /** Whether a piston that moves this block moves what touches it. */
    default boolean isStickyBlock(BlockState state) {
        throw added();
    }

    /**
     * Whether redstone dust beside it points at it. Vanilla asks without saying where, so here the level is
     * empty and the place is the origin.
     */
    default boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
        throw added();
    }

    private static AssertionError added() {
        return new AssertionError("BlockMixin did not apply");
    }
}
