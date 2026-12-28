package dev.gkissel.forgeweave.fabric.item;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;

/** Added to {@code BlockState}, where {@code BlockStateMixin} passes it on to the block. */
public interface BlockStateExtension {
    @Nullable
    default Integer getBeaconColorMultiplier(LevelReader level, BlockPos pos, BlockPos beaconPos) {
        throw new AssertionError("BlockStateMixin did not apply");
    }
}
