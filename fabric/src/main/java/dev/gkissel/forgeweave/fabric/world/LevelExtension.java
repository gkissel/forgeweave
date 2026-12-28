package dev.gkissel.forgeweave.fabric.world;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.fabric.transfer.BlockCapability;

/** Added to {@code Level}: what the block at a place offers. */
public interface LevelExtension {
    @Nullable
    default <T, C> T getCapability(BlockCapability<T, C> capability, BlockPos pos, @Nullable C side) {
        return capability.find((Level) this, pos, side);
    }

    /** NeoForge has to be told when an offer changes. Fabric's lookups ask again each time. */
    default void invalidateCapabilities(BlockPos pos) {}
}
