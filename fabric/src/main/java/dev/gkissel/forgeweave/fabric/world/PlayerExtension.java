package dev.gkissel.forgeweave.fabric.world;

import javax.annotation.Nullable;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

import dev.gkissel.forgeweave.fabric.event.MiningTarget;

/** Added to {@code Player}. */
public interface PlayerExtension {
    default boolean isFakePlayer() {
        return this instanceof FakePlayer;
    }

    /** How fast the player mines {@code state}, for listeners that also want to know where it is. */
    default float getDestroySpeed(BlockState state, @Nullable BlockPos pos) {
        MiningTarget self = (MiningTarget) this;
        BlockPos before = self.forgeweave$mine(pos);
        try {
            return ((Player) this).getDestroySpeed(state);
        } finally {
            self.forgeweave$mine(before);
        }
    }
}
