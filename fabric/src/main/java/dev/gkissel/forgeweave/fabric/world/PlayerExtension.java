package dev.gkissel.forgeweave.fabric.world;

import java.util.OptionalInt;
import java.util.function.Consumer;

import javax.annotation.Nullable;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

import dev.gkissel.forgeweave.fabric.event.MiningTarget;
import dev.gkissel.forgeweave.fabric.menu.DataMenuProvider;

/** Added to {@code Player}. */
public interface PlayerExtension {
    default boolean isFakePlayer() {
        return this instanceof FakePlayer;
    }

    /** Opens a menu whose client side reads what {@code data} writes. */
    default OptionalInt openMenu(@Nullable MenuProvider provider, Consumer<RegistryFriendlyByteBuf> data) {
        return ((Player) this).openMenu(provider == null ? null : new DataMenuProvider(provider, data));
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
