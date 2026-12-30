package dev.gkissel.forgeweave.fabric.item;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

/** The same as {@link IItemExtension} for blocks. {@code BlockMixin} holds what a plain block answers. */
public interface IBlockExtension {

    /** The colour, opaque ARGB, this block gives a beacon beam that passes through it, or null for none. */
    @Nullable
    default Integer getBeaconColorMultiplier(BlockState state, LevelReader level, BlockPos pos, BlockPos beaconPos) {
        throw added();
    }

    /** How much of its speed {@code entity} keeps when it bounces off this block. */
    default float getBounceRestitution(Level level, BlockPos pos, BlockState state, Entity entity) {
        throw added();
    }

    /** Whether a piston that moves this block moves what touches it. */
    default boolean isStickyBlock(BlockState state) {
        throw added();
    }

    /**
     * This block's state in the world went from {@code before} to {@code after}, or this block took another's place. Called
     * on both sides. The name is our own, so no other mod's method can clash with it. That lets {@code AddedMethods} leave it
     * out of {@code Block}, where it would win over the defaults of the interfaces our blocks implement.
     */
    default void forgeweave$onBlockStateChange(LevelReader level, BlockPos pos, BlockState before, BlockState after) {}

    private static AssertionError added() {
        return new AssertionError("BlockMixin did not apply");
    }

    /** Whether redstone dust next to the block points at it, though it gives no signal. */
    default boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
        throw new AssertionError("BlockMixin did not apply");
    }
}
